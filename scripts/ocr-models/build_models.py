#!/usr/bin/env python3
"""Makes the text recognition models Honmani downloads (release `ocr-models-1`) from the published ones.

    uv run --with torch --with onnx --with onnxruntime==1.32.0 --with onnxscript scripts/ocr-models/build_models.py OUT

Nothing is trained: the weights are the published ones, stored in 8 bits (block-wise, MatMulNBits) where a matrix
is large, and the graphs lose work Honmani never needs:

- comic-text-detector: only the boxes (`blk`), not the two page-sized masks (29 instead of 95 MB, 4 times faster).
- NDLOCR-Lite's layout model: 8-bit weights.
- NDLOCR-Lite's PARSeq line readers: the published graphs always unroll every character step (31, 51 or 101). Here one
  step runs in a `Loop` that ends at the end of the line and keeps the keys of earlier characters. Loading takes
  0.1 instead of 3 seconds each. The 30-character model repeats its correction step once instead of ten times: the
  same text in a test with 150 lines.
- CharSpot (manga text) is copied unchanged.
"""
import hashlib
import logging
import math
import sys
import tempfile
import urllib.request
import warnings
from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort
import torch
import torch.nn.functional as F
from onnx import TensorProto as T
from onnx import helper as h
from onnx import numpy_helper as nh
from onnx.utils import extract_model
from onnxruntime.quantization.matmul_nbits_quantizer import DefaultWeightOnlyQuantConfig, MatMulNBitsQuantizer
from torch import nn

warnings.filterwarnings("ignore")
logging.disable(logging.WARNING)

NDL = "https://lab.ndl.go.jp/dataset/ndlocr-lite/onnx/v2/"
SOURCES = {
    "detector": (
        "https://huggingface.co/dreMaz/mit_models/resolve/b7e650e27c946a8449d434e14d53128d00b300e3/comictextdetector.pt.onnx",
        "1a86ace74961413cbd650002e7bb4dcec4980ffa21b2f19b86933372071d718f",
    ),
    "charspot": (
        "https://huggingface.co/muscgab/manga-ocr-charspot/resolve/2727722459d7878ea17440ca8e47612179ba47cc/base/model_q8_fast.onnx",
        "1dd79d9ca25ee512a9791627fdf5844383055282177679cb6462046e34715175",
    ),
    "layout": (NDL + "deim-s-1024x1024-261124.onnx", "f9a41c8453dd687f370bee199fd6d47ecf583cc14f1d839a0b416db39b356e8c"),
    "p30": (NDL + "parseq-ndl-24x256-30-tiny-499epoch-261124.onnx", "063ec5b3201bce79d56c3ad73b5726cf76ec6a82f42e11a89466ae683755296c"),
    "p50": (NDL + "parseq-ndl-24x384-50-tiny-278epoch-261124.onnx", "d3dd9e7733aeff5c9f50687c7da6e8d01915a0bf07cfbefe1d9ac58241c61471"),
    "p100": (NDL + "parseq-ndl-24x768-100-tiny-153epoch-261124.onnx", "06462b0dbd5b0b8508545c8c3d485cf20dbf4ffa652fe145e69c9e7457080602"),
}
MEMORY = "/encoder/norm/LayerNormalization_output_0"
LAYER = "model.decoder.layers.0."
STEP = "/decoder/layers.0/"


def simplify(source, target):
    """Folds constants. Only optimisations that hold on every device: the rest is done when the app loads the model."""
    options = ort.SessionOptions()
    options.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_BASIC
    options.optimized_model_filepath = str(target)
    ort.InferenceSession(str(source), options, providers=["CPUExecutionProvider"])


def quantize(source, target):
    config = DefaultWeightOnlyQuantConfig(block_size=128, is_symmetric=True, accuracy_level=4, bits=8)
    quantizer = MatMulNBitsQuantizer(onnx.load(source), algo_config=config)
    quantizer.process()
    quantizer.model.save_model_to_file(str(target))


def heads(x, n):
    return x.reshape(-1, n, 32).transpose(0, 1)


class Weights:
    """The decoder's weights, read from the unrolled graph."""

    def __init__(self, path, steps):
        graph = onnx.load(path).graph
        self.values = {i.name: torch.from_numpy(nh.to_array(i).copy()) for i in graph.initializer}
        self.nodes = {n.name: n for n in graph.node}
        self.positions = self.values["/Expand_output_0"][0]  # [steps, 192]
        # The folded queries of the correction step: normalised, projected and scaled, [6, steps, 32].
        self.queries = self.values[self.nodes[f"{STEP}self_attn_{steps}/MatMul_2"].input[0]]
        self.memory_projection = next(
            n.name for n in graph.node
            if n.op_type == "Gemm" and "/cross_attn_" in n.name and n.input[1] in self.values
            and self.values[n.input[1]].shape == (192, 384)
        )
        assert self.positions.shape == (steps, 192) and self.queries.shape == (6, steps, 32)

    def linear(self, weight, bias):
        layer = nn.Linear(weight.shape[1], weight.shape[0])
        layer.weight.data, layer.bias.data = weight.contiguous(), bias
        return layer

    def named(self, name):
        return self.linear(self.values[name + ".weight"], self.values[name + ".bias"])

    def gemm(self, node):
        _, weight, bias = self.nodes[node].input
        return self.linear(self.values[weight].T, self.values[bias])

    def norm(self, name):
        layer = nn.LayerNorm(192, eps=1e-5)
        layer.weight.data, layer.bias.data = self.values[name + ".weight"], self.values[name + ".bias"]
        return layer


class Memory(nn.Module):
    """Keys and values of the picture, worked out once per line."""

    def __init__(self, w):
        super().__init__()
        self.project = w.gemm(w.memory_projection)

    def forward(self, memory):
        k, v = self.project(memory[0]).split(192, -1)
        return heads(k, 6), heads(v, 6)


class Reader(nn.Module):
    """One decoder layer and the choice of characters, for given queries."""

    def __init__(self, w):
        super().__init__()
        self.self_out = w.named(LAYER + "self_attn.out_proj")
        self.cross_out = w.named(LAYER + "cross_attn.out_proj")
        self.norm1, self.norm2 = w.norm(LAYER + "norm1"), w.norm(LAYER + "norm2")
        self.norm = w.norm("model.decoder.norm")
        self.cross_query = w.gemm(STEP + "cross_attn_3/MatMul/MatMulAddFusion")
        self.up = w.gemm(STEP + "linear1_3/MatMul/MatMulAddFusion")
        self.down = w.gemm(STEP + "linear2_3/MatMul/MatMulAddFusion")
        self.head = w.gemm("/head_3/MatMul/MatMulAddFusion")

    def forward(self, position, query, k, v, mk, mv, mask=None):
        joined = lambda y: y.transpose(0, 1).reshape(-1, 192)
        scores = query @ k.transpose(1, 2)
        if mask is not None:
            scores = scores + mask
        x = position + self.self_out(joined(torch.softmax(scores, -1) @ v))
        cross = heads(self.cross_query(self.norm1(x)), 6) * (1 / math.sqrt(32))
        x = x + self.cross_out(joined(torch.softmax(cross @ mk.transpose(1, 2), -1) @ mv))
        x = x + self.down(F.gelu(self.up(self.norm2(x))))
        return self.head(self.norm(x))


class Step(nn.Module):
    """Reads character [i], given the one before."""

    def __init__(self, w, reader):
        super().__init__()
        self.reader = reader
        self.letters = nn.Parameter(w.values["model.text_embed.embedding.weight"] * math.sqrt(192))
        self.context = nn.Parameter(torch.cat([torch.zeros(1, 192), w.positions[:-1]]))
        self.positions = nn.Parameter(w.positions)
        self.queries = nn.Parameter(w.queries.transpose(0, 1).contiguous())
        self.norm = w.norm(LAYER + "norm_c")
        self.project = w.gemm(STEP + "self_attn_3/MatMul_1/MatMulAddFusion")

    def forward(self, i, token, pk, pv, mk, mv):
        k, v = self.project(self.norm(self.letters[token] + self.context[i])).split(192, -1)
        k, v = torch.cat([pk, heads(k, 6)], 1), torch.cat([pv, heads(v, 6)], 1)
        logits = self.reader(self.positions[i], self.queries[i].transpose(0, 1), k, v, mk, mv)
        return torch.argmax(logits, -1), k, v


class Correction(nn.Module):
    """Reads every character once more, knowing the ones around it."""

    def __init__(self, w, reader, steps, own_character):
        super().__init__()
        self.reader, self.steps, self.own_character = reader, steps, own_character
        self.positions, self.queries = nn.Parameter(w.positions), nn.Parameter(w.queries)

    def forward(self, k, v, mk, mv):
        n = k.shape[1]
        rows = torch.arange(self.steps)[: n + 2]
        mask = (torch.arange(n)[None, :] == rows[:, None] + 1).float() * self.own_character
        return self.reader(self.positions[: n + 2], self.queries[:, : n + 2], k, v, mk, mv, mask)[None]


def join(encoder, memory, step, correction, steps, target):
    encoder, memory, step, correction = (onnx.load(x) for x in (encoder, memory, step, correction))
    memory_name = encoder.graph.output[0].name

    def prefix(graph, p, keep, rename={}):
        name = lambda n: rename.get(n, n if n == "" or n in keep else p + n)
        for node in graph.node:
            node.name = p + node.name
            node.input[:] = [name(x) for x in node.input]
            node.output[:] = [name(x) for x in node.output]
        for i in graph.initializer:
            i.name = name(i.name)

    prefix(memory.graph, "m_", ["mk", "mv"], {"mem": memory_name})
    prefix(step.graph, "s_", ["i", "token", "pk", "pv", "mk", "mv", "next", "nk", "nv"])
    prefix(correction.graph, "r_", ["mk", "mv", "logits"], {"k": "fk", "v": "fv"})

    # Weights the loop and the correction share are kept once.
    shared, first, rename = [], {}, {}
    for graph in (step.graph, correction.graph):
        for i in graph.initializer:
            key = (tuple(i.dims), i.data_type, nh.to_array(i).tobytes())
            if key in first:
                rename[i.name] = first[key]
            else:
                first[key] = i.name
                shared.append(i)
        for node in graph.node:
            node.input[:] = [rename.get(x, x) for x in node.input]

    number = lambda n, s: h.make_tensor_value_info(n, T.INT64, s)
    flag = lambda n: h.make_tensor_value_info(n, T.BOOL, [])
    keys = lambda n, d: h.make_tensor_value_info(n, T.FLOAT, [6, d, 32])
    constant = lambda n, v, t: nh.from_array(np.array(v, t), n)
    body = h.make_graph(
        [h.make_node("Unsqueeze", ["iteration", "axis"], ["i"]), *step.graph.node,
         h.make_node("Squeeze", ["next", "axis"], ["character"]),
         h.make_node("Equal", ["character", "end"], ["done"]), h.make_node("Not", ["done"], ["go"])],
        "line",
        [number("iteration", []), flag("going"), number("token", [1]), keys("pk", "p"), keys("pv", "p")],
        [flag("go"), number("next", [1]), keys("nk", "q"), keys("nv", "q")],
    )
    graph = h.make_graph(
        [*encoder.graph.node, *memory.graph.node,
         h.make_node("Loop", ["steps", "yes", "start", "none", "none"], ["last", "fk", "fv"], body=body),
         *correction.graph.node],
        "parseq", list(encoder.graph.input), [h.make_tensor_value_info("logits", T.FLOAT, [1, "characters", 7142])],
        initializer=[
            *encoder.graph.initializer, *memory.graph.initializer, *shared,
            constant("axis", [0], np.int64), constant("end", 0, np.int64), constant("steps", steps, np.int64),
            constant("yes", True, bool), constant("start", [7142], np.int64),
            nh.from_array(np.zeros((6, 0, 32), np.float32), "none"),
        ],
    )
    versions = {}
    for model in (encoder, memory, step, correction):
        for o in model.opset_import:
            versions[o.domain] = max(versions.get(o.domain, 0), o.version)
    model = h.make_model(graph, opset_imports=[h.make_opsetid(*o) for o in versions.items()], ir_version=8)
    onnx.checker.check_model(model)
    onnx.save(model, target)


def rebuild_parseq(source, target, characters, width, work):
    steps = characters + 1
    simplify(source, work / "flat.onnx")
    w = Weights(work / "flat.onnx", steps)
    reader = Reader(w)
    extract_model(str(source), str(work / "encoder.onnx"), ["images"], [MEMORY])
    quantize(work / "encoder.onnx", work / "encoder.q8.onnx")
    size, some, mem = width // 8 * 6, torch.randn(6, 3, 32), torch.randn(6, width // 8 * 6, 32)
    export = dict(opset_version=17, dynamo=False)
    grows = lambda **names: {n: {1: d} for n, d in names.items()}
    torch.onnx.export(Memory(w).eval(), (torch.randn(1, size, 192),), work / "memory.onnx", input_names=["mem"],
                      output_names=["mk", "mv"], dynamic_axes=grows(mem="m", mk="m", mv="m"), **export)
    torch.onnx.export(Step(w, reader).eval(), (torch.tensor([3]), torch.tensor([5]), some, some, mem, mem), work / "step.onnx",
                      input_names=["i", "token", "pk", "pv", "mk", "mv"], output_names=["next", "nk", "nv"],
                      dynamic_axes=grows(pk="p", pv="p", nk="q", nv="q", mk="m", mv="m"), **export)
    # The published 100-character graph adds 1 to a character's own score here where the others leave it out.
    correction = Correction(w, reader, steps, 1.0 if characters == 100 else -1e9).eval()
    torch.onnx.export(correction, (some, some, mem, mem), work / "correction.onnx", input_names=["k", "v", "mk", "mv"],
                      output_names=["logits"], dynamic_axes=grows(k="p", v="p", mk="m", mv="m", logits="r"), **export)
    join(work / "encoder.q8.onnx", work / "memory.onnx", work / "step.onnx", work / "correction.onnx", steps, target)


def main():
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=out) as folder:
        work = Path(folder)
        source = {}
        for name, (url, sha256) in SOURCES.items():
            data = urllib.request.urlopen(url, timeout=120).read()
            assert hashlib.sha256(data).hexdigest() == sha256, f"{url} has changed"
            source[name] = work / f"{name}.source.onnx"
            source[name].write_bytes(data)
        (out / "charspot-base-q8.onnx").write_bytes(source["charspot"].read_bytes())
        extract_model(str(source["detector"]), str(out / "comic-text-detector-boxes.onnx"), ["images"], ["blk"])
        simplify(source["layout"], work / "layout.onnx")
        quantize(work / "layout.onnx", out / "ndl-deim-s-q8.onnx")
        for characters, width in ((30, 256), (50, 384), (100, 768)):
            rebuild_parseq(source[f"p{characters}"], out / f"ndl-parseq-{characters}-q8.onnx", characters, width, work)
    for path in sorted(out.glob("*.onnx")):
        print(path.name, path.stat().st_size, hashlib.sha256(path.read_bytes()).hexdigest())


main()
