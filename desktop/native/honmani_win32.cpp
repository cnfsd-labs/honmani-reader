/*
 * Honmani Desktop Windows native JNI bridge (WebView2, OneCore/SAPI5 TTS, Media Foundation).
 * Copyright (C) CNFSD Labs
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

#ifndef UNICODE
#define UNICODE
#endif
#ifndef _UNICODE
#define _UNICODE
#endif
#ifndef NOMINMAX
#define NOMINMAX
#endif

#include <jni.h>
#include <windows.h>
#ifdef GetCurrentTime
#undef GetCurrentTime
#endif
#include <objbase.h>
#include <ole2.h>
#include <oleauto.h>
#include <shlwapi.h>
#include <mmreg.h>
#include <sapi.h>
#include <mfapi.h>
#include <mfidl.h>
#include <mfmediaengine.h>
#include <mferror.h>
#include <propsys.h>
#include <WebView2.h>
#include <WebView2EnvironmentOptions.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <condition_variable>
#include <cstdint>
#include <cwctype>
#include <deque>
#include <functional>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <unordered_map>
#include <unordered_set>
#include <utility>
#include <vector>

static_assert(sizeof(wchar_t) == sizeof(jchar), "Expected 16-bit UTF-16 wchar_t on Windows");

namespace {

constexpr wchar_t kReaderOrigin[] = L"https://appassets.androidplatform.net";
constexpr wchar_t kReaderOriginSlash[] = L"https://appassets.androidplatform.net/";
constexpr wchar_t kBlobReaderPrefix[] = L"blob:https://appassets.androidplatform.net/";
constexpr wchar_t kOneCoreVoicesCategory[] = L"HKEY_LOCAL_MACHINE\\SOFTWARE\\Microsoft\\Speech_OneCore\\Voices";
constexpr UINT kWmExecTasks = WM_APP + 1;
constexpr UINT kWmShutdown = WM_APP + 2;

// Shim bridging Android's window.honmani (postMessage, onmessage, addEventListener('message'))
// to WebView2's window.chrome.webview.
constexpr wchar_t kHonmaniShimScript[] = LR"JS(
(() => {
  'use strict';
  if (window.honmani) return;
  const listeners = new Set();
  let onMessageHandler = null;
  const dispatch = (event) => {
    const payload = typeof event.data === 'string' ? event.data : JSON.stringify(event.data);
    const wrapped = { data: payload };
    if (typeof onMessageHandler === 'function') {
      try { onMessageHandler(wrapped); } catch (_) {}
    }
    for (const fn of Array.from(listeners)) {
      try { fn(wrapped); } catch (_) {}
    }
  };
  if (window.chrome && window.chrome.webview) {
    window.chrome.webview.addEventListener('message', dispatch);
  }
  window.honmani = {
    postMessage(msg) {
      if (window.chrome && window.chrome.webview) {
        window.chrome.webview.postMessage(typeof msg === 'string' ? msg : String(msg));
      }
    },
    addEventListener(type, fn) {
      if (type === 'message' && typeof fn === 'function') listeners.add(fn);
    },
    removeEventListener(type, fn) {
      if (type === 'message') listeners.delete(fn);
    },
    get onmessage() { return onMessageHandler; },
    set onmessage(fn) { onMessageHandler = typeof fn === 'function' ? fn : null; },
  };
})();
)JS";

// ---------------------------------------------------------------------------
// Minimal RAII COM smart pointer and generic COM callback wrapper
// ---------------------------------------------------------------------------

template <typename T>
class ComPtr {
public:
    ComPtr() = default;
    ComPtr(std::nullptr_t) {}

    explicit ComPtr(T* ptr) : ptr_(ptr) {}

    ComPtr(const ComPtr& other) : ptr_(other.ptr_) {
        if (ptr_) ptr_->AddRef();
    }

    ComPtr(ComPtr&& other) noexcept : ptr_(other.ptr_) {
        other.ptr_ = nullptr;
    }

    ~ComPtr() { Reset(); }

    ComPtr& operator=(const ComPtr& other) {
        if (this != &other) {
            Reset();
            ptr_ = other.ptr_;
            if (ptr_) ptr_->AddRef();
        }
        return *this;
    }

    ComPtr& operator=(ComPtr&& other) noexcept {
        if (this != &other) {
            Reset();
            ptr_ = other.ptr_;
            other.ptr_ = nullptr;
        }
        return *this;
    }

    ComPtr& operator=(std::nullptr_t) {
        Reset();
        return *this;
    }

    void Reset() {
        if (ptr_) {
            ptr_->Release();
            ptr_ = nullptr;
        }
    }

    T* Get() const { return ptr_; }
    T* operator->() const { return ptr_; }
    explicit operator bool() const { return ptr_ != nullptr; }

    T** ReleaseAndGetAddressOf() {
        Reset();
        return &ptr_;
    }

    template <typename U>
    HRESULT As(ComPtr<U>& out) const {
        if (!ptr_) return E_POINTER;
        return ptr_->QueryInterface(__uuidof(U), reinterpret_cast<void**>(out.ReleaseAndGetAddressOf()));
    }

private:
    T* ptr_ = nullptr;
};

struct CoTaskMemWstr {
    LPWSTR ptr = nullptr;
    CoTaskMemWstr() = default;
    ~CoTaskMemWstr() {
        if (ptr) CoTaskMemFree(ptr);
    }
    CoTaskMemWstr(const CoTaskMemWstr&) = delete;
    CoTaskMemWstr& operator=(const CoTaskMemWstr&) = delete;
    LPWSTR* Put() {
        if (ptr) {
            CoTaskMemFree(ptr);
            ptr = nullptr;
        }
        return &ptr;
    }
};

struct ComInitGuard {
    bool shouldUninit = false;
    explicit ComInitGuard(DWORD coinit = COINIT_APARTMENTTHREADED) {
        HRESULT hr = CoInitializeEx(nullptr, coinit);
        shouldUninit = (hr == S_OK || hr == S_FALSE);
    }
    ~ComInitGuard() {
        if (shouldUninit) CoUninitialize();
    }
    ComInitGuard(const ComInitGuard&) = delete;
    ComInitGuard& operator=(const ComInitGuard&) = delete;
};

// Concrete WebView2 callback adapters (exact virtual Invoke signatures).
template <typename Interface, typename Arg1, typename Arg2, typename Fn>
class ComCallback2 final : public Interface {
public:
    explicit ComCallback2(Fn fn) : fn_(std::move(fn)) {}
    ULONG STDMETHODCALLTYPE AddRef() override {
        return static_cast<ULONG>(refCount_.fetch_add(1, std::memory_order_relaxed) + 1);
    }
    ULONG STDMETHODCALLTYPE Release() override {
        ULONG next = static_cast<ULONG>(refCount_.fetch_sub(1, std::memory_order_acq_rel) - 1);
        if (next == 0) delete this;
        return next;
    }
    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID riid, void** ppvObject) override {
        if (!ppvObject) return E_POINTER;
        if (riid == IID_IUnknown || riid == __uuidof(Interface)) {
            *ppvObject = static_cast<Interface*>(this);
            AddRef();
            return S_OK;
        }
        *ppvObject = nullptr;
        return E_NOINTERFACE;
    }
    HRESULT STDMETHODCALLTYPE Invoke(Arg1 a1, Arg2 a2) override {
        try {
            return fn_(a1, a2);
        } catch (...) {
            return E_FAIL;
        }
    }

private:
    std::atomic<long> refCount_{1};
    Fn fn_;
};

template <typename Interface, typename Arg1, typename Arg2, typename Fn>
ComPtr<Interface> MakeCallback2(Fn fn) {
    return ComPtr<Interface>(new ComCallback2<Interface, Arg1, Arg2, Fn>(std::move(fn)));
}

// ---------------------------------------------------------------------------
// Global JVM state and UTF-16 JNI helpers
// ---------------------------------------------------------------------------

JavaVM* g_jvm = nullptr;
jclass g_bridgeClass = nullptr;
jmethodID g_onWebViewReady = nullptr;
jmethodID g_onAssetRequest = nullptr;
jmethodID g_onWebMessage = nullptr;
jmethodID g_onExternalNavigation = nullptr;
jmethodID g_onNavigationCompleted = nullptr;
jmethodID g_onHistoryChanged = nullptr;
jmethodID g_onEvalResult = nullptr;
jmethodID g_onTtsDone = nullptr;
jmethodID g_onAudioReady = nullptr;
jmethodID g_onAudioEnded = nullptr;
jmethodID g_onAudioError = nullptr;
jmethodID g_integerIntValue = nullptr;

class JniEnvGuard {
public:
    JniEnvGuard() {
        if (!g_jvm) return;
        jint rc = g_jvm->GetEnv(reinterpret_cast<void**>(&env_), JNI_VERSION_1_8);
        if (rc == JNI_EDETACHED) {
            if (g_jvm->AttachCurrentThread(reinterpret_cast<void**>(&env_), nullptr) == JNI_OK) {
                attached_ = true;
            } else {
                env_ = nullptr;
            }
        } else if (rc != JNI_OK) {
            env_ = nullptr;
        }
    }

    ~JniEnvGuard() {
        if (attached_ && g_jvm) {
            g_jvm->DetachCurrentThread();
        }
    }

    JNIEnv* Get() const { return env_; }
    explicit operator bool() const { return env_ != nullptr; }

    JniEnvGuard(const JniEnvGuard&) = delete;
    JniEnvGuard& operator=(const JniEnvGuard&) = delete;

private:
    JNIEnv* env_ = nullptr;
    bool attached_ = false;
};

std::wstring JStringToWString(JNIEnv* env, jstring jstr) {
    if (!jstr) return {};
    jsize len = env->GetStringLength(jstr);
    if (len <= 0) return {};
    const jchar* chars = env->GetStringChars(jstr, nullptr);
    if (!chars) return {};
    std::wstring result(reinterpret_cast<const wchar_t*>(chars), static_cast<size_t>(len));
    env->ReleaseStringChars(jstr, chars);
    return result;
}

jstring WStringToJString(JNIEnv* env, const std::wstring& str) {
    return env->NewString(reinterpret_cast<const jchar*>(str.data()), static_cast<jsize>(str.size()));
}

jstring WStrPtrToJString(JNIEnv* env, LPCWSTR str) {
    if (!str) return nullptr;
    size_t len = wcslen(str);
    return env->NewString(reinterpret_cast<const jchar*>(str), static_cast<jsize>(len));
}

void ClearPendingException(JNIEnv* env) {
    if (env && env->ExceptionCheck()) {
        env->ExceptionClear();
    }
}

bool StartsWithIgnoreCase(const std::wstring& value, const wchar_t* prefix) {
    size_t prefixLen = wcslen(prefix);
    if (value.size() < prefixLen) return false;
    for (size_t i = 0; i < prefixLen; ++i) {
        if (std::towlower(value[i]) != std::towlower(prefix[i])) return false;
    }
    return true;
}

bool IsReaderOriginUrl(const std::wstring& url) {
    if (StartsWithIgnoreCase(url, kReaderOriginSlash)) return true;
    size_t originLen = wcslen(kReaderOrigin);
    if (url.size() == originLen && StartsWithIgnoreCase(url, kReaderOrigin)) return true;
    if (url.size() > originLen && StartsWithIgnoreCase(url, kReaderOrigin)) {
        wchar_t next = url[originLen];
        return next == L'/' || next == L'?' || next == L'#';
    }
    return false;
}

bool IsExternalHttpUrl(const std::wstring& url) {
    return StartsWithIgnoreCase(url, L"https://") || StartsWithIgnoreCase(url, L"http://");
}

LPCWSTR ReasonPhraseForStatus(int status) {
    switch (status) {
        case 200: return L"OK";
        case 204: return L"No Content";
        case 400: return L"Bad Request";
        case 403: return L"Forbidden";
        case 404: return L"Not Found";
        default: return L"OK";
    }
}

std::wstring FormatHResult(HRESULT hr) {
    wchar_t buf[64];
    swprintf_s(buf, L"HRESULT 0x%08X", static_cast<unsigned int>(hr));
    return std::wstring(buf);
}

// ---------------------------------------------------------------------------
// JVM callback dispatchers
// ---------------------------------------------------------------------------

void NotifyWebViewReady(jlong handle, bool success, const std::wstring& error) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onWebViewReady) return;
    JNIEnv* env = guard.Get();
    jstring jErr = error.empty() ? nullptr : WStringToJString(env, error);
    env->CallStaticVoidMethod(g_bridgeClass, g_onWebViewReady, handle, success ? JNI_TRUE : JNI_FALSE, jErr);
    if (jErr) env->DeleteLocalRef(jErr);
    ClearPendingException(env);
}

struct AssetReply {
    int status = 404;
    std::wstring mimeType = L"text/plain";
    std::wstring cspHeader;
    std::vector<uint8_t> body;
};

AssetReply RequestAssetFromJvm(jlong handle, const std::wstring& url) {
    AssetReply reply;
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onAssetRequest) return reply;
    JNIEnv* env = guard.Get();

    jstring jUrl = WStringToJString(env, url);
    auto arr = static_cast<jobjectArray>(env->CallStaticObjectMethod(g_bridgeClass, g_onAssetRequest, handle, jUrl));
    env->DeleteLocalRef(jUrl);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        if (arr) env->DeleteLocalRef(arr);
        return reply;
    }
    if (!arr || env->GetArrayLength(arr) < 4) {
        if (arr) env->DeleteLocalRef(arr);
        return reply;
    }

    jobject statusObj = env->GetObjectArrayElement(arr, 0);
    if (statusObj && g_integerIntValue) {
        reply.status = env->CallIntMethod(statusObj, g_integerIntValue);
        ClearPendingException(env);
    }
    if (statusObj) env->DeleteLocalRef(statusObj);

    auto mimeObj = static_cast<jstring>(env->GetObjectArrayElement(arr, 1));
    if (mimeObj) {
        std::wstring m = JStringToWString(env, mimeObj);
        if (!m.empty()) reply.mimeType = std::move(m);
        env->DeleteLocalRef(mimeObj);
    }

    auto cspObj = static_cast<jstring>(env->GetObjectArrayElement(arr, 2));
    if (cspObj) {
        reply.cspHeader = JStringToWString(env, cspObj);
        env->DeleteLocalRef(cspObj);
    }

    auto bytesObj = static_cast<jbyteArray>(env->GetObjectArrayElement(arr, 3));
    if (bytesObj) {
        jsize len = env->GetArrayLength(bytesObj);
        if (len > 0) {
            reply.body.resize(static_cast<size_t>(len));
            env->GetByteArrayRegion(bytesObj, 0, len, reinterpret_cast<jbyte*>(reply.body.data()));
            ClearPendingException(env);
        }
        env->DeleteLocalRef(bytesObj);
    }

    env->DeleteLocalRef(arr);
    return reply;
}

void NotifyWebMessage(jlong handle, const std::wstring& json) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onWebMessage) return;
    JNIEnv* env = guard.Get();
    jstring jJson = WStringToJString(env, json);
    env->CallStaticVoidMethod(g_bridgeClass, g_onWebMessage, handle, jJson);
    env->DeleteLocalRef(jJson);
    ClearPendingException(env);
}

void NotifyExternalNavigation(jlong handle, const std::wstring& url) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onExternalNavigation) return;
    JNIEnv* env = guard.Get();
    jstring jUrl = WStringToJString(env, url);
    env->CallStaticVoidMethod(g_bridgeClass, g_onExternalNavigation, handle, jUrl);
    env->DeleteLocalRef(jUrl);
    ClearPendingException(env);
}

void NotifyNavigationCompleted(jlong handle, const std::wstring& url, bool success) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onNavigationCompleted) return;
    JNIEnv* env = guard.Get();
    jstring jUrl = WStringToJString(env, url);
    env->CallStaticVoidMethod(g_bridgeClass, g_onNavigationCompleted, handle, jUrl, success ? JNI_TRUE : JNI_FALSE);
    env->DeleteLocalRef(jUrl);
    ClearPendingException(env);
}

void NotifyHistoryChanged(jlong handle, const std::wstring& url) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onHistoryChanged) return;
    JNIEnv* env = guard.Get();
    jstring jUrl = WStringToJString(env, url);
    env->CallStaticVoidMethod(g_bridgeClass, g_onHistoryChanged, handle, jUrl);
    env->DeleteLocalRef(jUrl);
    ClearPendingException(env);
}

void NotifyEvalResult(jlong evalId, LPCWSTR resultJson) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onEvalResult) return;
    JNIEnv* env = guard.Get();
    jstring jResult = WStrPtrToJString(env, resultJson);
    env->CallStaticVoidMethod(g_bridgeClass, g_onEvalResult, evalId, jResult);
    if (jResult) env->DeleteLocalRef(jResult);
    ClearPendingException(env);
}

void NotifyTtsDone(jlong requestId, bool ok) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onTtsDone) return;
    JNIEnv* env = guard.Get();
    env->CallStaticVoidMethod(g_bridgeClass, g_onTtsDone, requestId, ok ? JNI_TRUE : JNI_FALSE);
    ClearPendingException(env);
}

void NotifyAudioReady(jlong audioHandle) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onAudioReady) return;
    JNIEnv* env = guard.Get();
    env->CallStaticVoidMethod(g_bridgeClass, g_onAudioReady, audioHandle);
    ClearPendingException(env);
}

void NotifyAudioEnded(jlong audioHandle) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onAudioEnded) return;
    JNIEnv* env = guard.Get();
    env->CallStaticVoidMethod(g_bridgeClass, g_onAudioEnded, audioHandle);
    ClearPendingException(env);
}

void NotifyAudioError(jlong audioHandle, jint code) {
    JniEnvGuard guard;
    if (!guard || !g_bridgeClass || !g_onAudioError) return;
    JNIEnv* env = guard.Get();
    env->CallStaticVoidMethod(g_bridgeClass, g_onAudioError, audioHandle, code);
    ClearPendingException(env);
}

// ---------------------------------------------------------------------------
// 1. WebView2 STA thread and host instances
// ---------------------------------------------------------------------------

struct WebViewInstance {
    jlong handle = 0;
    HWND parentHwnd = nullptr;
    RECT bounds{0, 0, 800, 600};
    bool visible = true;
    bool destroyed = false;

    std::wstring userDataFolder;
    std::wstring startUrl;
    std::vector<std::wstring> documentStartScripts;

    ComPtr<ICoreWebView2Environment> environment;
    ComPtr<ICoreWebView2Controller> controller;
    ComPtr<ICoreWebView2> webview;
};

class WebViewStaDispatcher {
public:
    static WebViewStaDispatcher& Instance() {
        static WebViewStaDispatcher* instance = new WebViewStaDispatcher();  // Never destroyed, see g_webviews.
        return *instance;
    }

    bool EnsureStarted() {
        std::unique_lock<std::mutex> lock(mutex_);
        if (started_) return msgHwnd_ != nullptr;
        started_ = true;
        ready_ = false;
        thread_ = std::thread([this]() { RunLoop(); });
        cv_.wait(lock, [this]() { return ready_; });
        return msgHwnd_ != nullptr;
    }

    void Post(std::function<void()> task) {
        if (!EnsureStarted()) return;
        HWND hwnd = nullptr;
        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (shuttingDown_ || !msgHwnd_) return;
            tasks_.push_back(std::move(task));
            hwnd = msgHwnd_;
        }
        PostMessageW(hwnd, kWmExecTasks, 0, 0);
    }

    void Shutdown() {
        HWND hwnd = nullptr;
        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (!started_ || shuttingDown_) return;
            shuttingDown_ = true;
            hwnd = msgHwnd_;
        }
        if (hwnd) {
            PostMessageW(hwnd, kWmShutdown, 0, 0);
        }
        if (thread_.joinable()) {
            thread_.join();
        }
    }

private:
    static LRESULT CALLBACK WndProc(HWND hwnd, UINT msg, WPARAM wParam, LPARAM lParam) {
        if (msg == kWmExecTasks) {
            auto* self = reinterpret_cast<WebViewStaDispatcher*>(GetWindowLongPtrW(hwnd, GWLP_USERDATA));
            if (self) self->DrainTasks();
            return 0;
        }
        if (msg == kWmShutdown) {
            PostQuitMessage(0);
            return 0;
        }
        return DefWindowProcW(hwnd, msg, wParam, lParam);
    }

    void DrainTasks() {
        std::deque<std::function<void()>> batch;
        {
            std::lock_guard<std::mutex> lock(mutex_);
            batch.swap(tasks_);
        }
        for (auto& task : batch) {
            try {
                task();
            } catch (...) {
                // Keep STA loop healthy.
            }
        }
    }

    void RunLoop() {
        HRESULT oleHr = OleInitialize(nullptr);
        bool oleInit = (oleHr == S_OK || oleHr == S_FALSE);

        const wchar_t* className = L"HonmaniWebView2StaWindow";
        WNDCLASSEXW wc{};
        wc.cbSize = sizeof(wc);
        wc.lpfnWndProc = WndProc;
        wc.hInstance = GetModuleHandleW(nullptr);
        wc.lpszClassName = className;
        RegisterClassExW(&wc);

        HWND hwnd = CreateWindowExW(
            0, className, L"", 0,
            0, 0, 0, 0,
            HWND_MESSAGE, nullptr, wc.hInstance, nullptr);

        if (hwnd) {
            SetWindowLongPtrW(hwnd, GWLP_USERDATA, reinterpret_cast<LONG_PTR>(this));
        }

        {
            std::lock_guard<std::mutex> lock(mutex_);
            msgHwnd_ = hwnd;
            ready_ = true;
        }
        cv_.notify_all();

        if (hwnd) {
            MSG msg{};
            while (GetMessageW(&msg, nullptr, 0, 0) > 0) {
                TranslateMessage(&msg);
                DispatchMessageW(&msg);
            }
            DestroyWindow(hwnd);
        }

        {
            std::lock_guard<std::mutex> lock(mutex_);
            msgHwnd_ = nullptr;
            tasks_.clear();
        }

        if (oleInit) OleUninitialize();
    }

    std::mutex mutex_;
    std::condition_variable cv_;
    std::deque<std::function<void()>> tasks_;
    std::thread thread_;
    HWND msgHwnd_ = nullptr;
    bool started_ = false;
    bool ready_ = false;
    bool shuttingDown_ = false;
};

std::mutex g_webviewsMutex;
// Never destroyed, like the thread owners above and below: when the program exits, Windows ends all
// threads before this library's destructors run. A destructor would then release COM objects without
// their thread, or find a std::thread that was never joined, which aborts with a crash report.
std::unordered_map<jlong, std::shared_ptr<WebViewInstance>>& g_webviews =
    *new std::unordered_map<jlong, std::shared_ptr<WebViewInstance>>();

std::shared_ptr<WebViewInstance> FindWebView(jlong handle) {
    std::lock_guard<std::mutex> lock(g_webviewsMutex);
    auto it = g_webviews.find(handle);
    return it != g_webviews.end() ? it->second : nullptr;
}

void ConfigureWebViewOnSta(const std::shared_ptr<WebViewInstance>& inst) {
    if (inst->destroyed || !inst->webview || !inst->controller) return;

    // Configure WebView2 settings cleanly.
    ComPtr<ICoreWebView2Settings> settings;
    if (SUCCEEDED(inst->webview->get_Settings(settings.ReleaseAndGetAddressOf())) && settings) {
        settings->put_IsScriptEnabled(TRUE);
        settings->put_IsWebMessageEnabled(TRUE);
        settings->put_AreDefaultScriptDialogsEnabled(FALSE);
        settings->put_AreDevToolsEnabled(FALSE);
        settings->put_IsStatusBarEnabled(FALSE);
        settings->put_IsBuiltInErrorPageEnabled(FALSE);
        // SmartScreen would ask Microsoft about the pages; they are all Honmani's own files.
        ComPtr<ICoreWebView2Settings8> settings8;
        if (SUCCEEDED(settings.As(settings8)) && settings8) {
            settings8->put_IsReputationCheckingRequired(FALSE);
        }
    }

    // Disable external drag-and-drop on WebView2 so dropped files always reach AWT DropTarget.
#ifdef __ICoreWebView2Controller4_INTERFACE_DEFINED__
    ComPtr<ICoreWebView2Controller4> controller4;
    if (SUCCEEDED(inst->controller.As(controller4)) && controller4) {
        controller4->put_AllowExternalDrop(FALSE);
    }
#endif

    inst->controller->put_Bounds(inst->bounds);
    inst->controller->put_IsVisible(inst->visible ? TRUE : FALSE);

    // Intercept all resource requests: serve reader origin via JVM, block all other origins with 403.
    inst->webview->AddWebResourceRequestedFilter(L"*", COREWEBVIEW2_WEB_RESOURCE_CONTEXT_ALL);

    EventRegistrationToken token{};
    auto weak = std::weak_ptr<WebViewInstance>(inst);

    auto resourceHandler = MakeCallback2<
        ICoreWebView2WebResourceRequestedEventHandler,
        ICoreWebView2*,
        ICoreWebView2WebResourceRequestedEventArgs*>(
        [weak](ICoreWebView2*, ICoreWebView2WebResourceRequestedEventArgs* args) -> HRESULT {
            auto locked = weak.lock();
            if (!locked || locked->destroyed || !locked->environment || !args) return S_OK;

            ComPtr<ICoreWebView2WebResourceRequest> request;
            if (FAILED(args->get_Request(request.ReleaseAndGetAddressOf())) || !request) return S_OK;

            CoTaskMemWstr uri;
            if (FAILED(request->get_Uri(uri.Put())) || !uri.ptr) return S_OK;
            std::wstring url(uri.ptr);

            // Allow ttu's own EPUB worker blob: URLs and inline data: URLs.
            if (StartsWithIgnoreCase(url, kBlobReaderPrefix) || StartsWithIgnoreCase(url, L"data:")) {
                return S_OK;
            }

            if (IsReaderOriginUrl(url)) {
                AssetReply reply = RequestAssetFromJvm(locked->handle, url);
                ComPtr<IStream> stream(SHCreateMemStream(
                    reply.body.empty() ? nullptr : reply.body.data(),
                    static_cast<UINT>(reply.body.size())));

                std::wstring headers;
                headers.reserve(256 + reply.cspHeader.size());
                headers += L"Content-Type: ";
                headers += reply.mimeType;
                headers += L"\r\nX-Content-Type-Options: nosniff";
                headers += L"\r\nAccess-Control-Allow-Origin: ";
                headers += kReaderOrigin;
                if (!reply.cspHeader.empty()) {
                    headers += L"\r\nContent-Security-Policy: ";
                    headers += reply.cspHeader;
                }

                ComPtr<ICoreWebView2WebResourceResponse> response;
                HRESULT hr = locked->environment->CreateWebResourceResponse(
                    stream.Get(),
                    reply.status,
                    ReasonPhraseForStatus(reply.status),
                    headers.c_str(),
                    response.ReleaseAndGetAddressOf());
                if (SUCCEEDED(hr) && response) {
                    args->put_Response(response.Get());
                }
                return S_OK;
            }

            // Block every external/unknown origin with 403 Forbidden.
            ComPtr<ICoreWebView2WebResourceResponse> blocked;
            if (SUCCEEDED(locked->environment->CreateWebResourceResponse(
                    nullptr,
                    403,
                    L"Forbidden",
                    L"Content-Type: text/plain\r\nX-Content-Type-Options: nosniff",
                    blocked.ReleaseAndGetAddressOf())) && blocked) {
                args->put_Response(blocked.Get());
            }
            return S_OK;
        });
    inst->webview->add_WebResourceRequested(resourceHandler.Get(), &token);

    // Restrict navigations to reader origin; forward user-initiated http/https links to JVM.
    auto navStartingHandler = MakeCallback2<
        ICoreWebView2NavigationStartingEventHandler,
        ICoreWebView2*,
        ICoreWebView2NavigationStartingEventArgs*>(
        [weak](ICoreWebView2*, ICoreWebView2NavigationStartingEventArgs* args) -> HRESULT {
            auto locked = weak.lock();
            if (!locked || locked->destroyed || !args) return S_OK;

            CoTaskMemWstr uri;
            if (FAILED(args->get_Uri(uri.Put())) || !uri.ptr) {
                args->put_Cancel(TRUE);
                return S_OK;
            }
            std::wstring url(uri.ptr);
            if (IsReaderOriginUrl(url)) {
                args->put_Cancel(FALSE);
                return S_OK;
            }

            args->put_Cancel(TRUE);
            BOOL userInitiated = FALSE;
            args->get_IsUserInitiated(&userInitiated);
            if (userInitiated && IsExternalHttpUrl(url)) {
                NotifyExternalNavigation(locked->handle, url);
            }
            return S_OK;
        });
    inst->webview->add_NavigationStarting(navStartingHandler.Get(), &token);

    // Cancel popup windows; open user-initiated http/https links externally via JVM.
    auto newWindowHandler = MakeCallback2<
        ICoreWebView2NewWindowRequestedEventHandler,
        ICoreWebView2*,
        ICoreWebView2NewWindowRequestedEventArgs*>(
        [weak](ICoreWebView2*, ICoreWebView2NewWindowRequestedEventArgs* args) -> HRESULT {
            auto locked = weak.lock();
            if (!locked || locked->destroyed || !args) return S_OK;
            args->put_Handled(TRUE);

            BOOL userInitiated = FALSE;
            args->get_IsUserInitiated(&userInitiated);
            CoTaskMemWstr uri;
            if (userInitiated && SUCCEEDED(args->get_Uri(uri.Put())) && uri.ptr) {
                std::wstring url(uri.ptr);
                if (IsExternalHttpUrl(url) && !IsReaderOriginUrl(url)) {
                    NotifyExternalNavigation(locked->handle, url);
                }
            }
            return S_OK;
        });
    inst->webview->add_NewWindowRequested(newWindowHandler.Get(), &token);

    // Forward JSON web messages from the reader origin only.
    auto webMessageHandler = MakeCallback2<
        ICoreWebView2WebMessageReceivedEventHandler,
        ICoreWebView2*,
        ICoreWebView2WebMessageReceivedEventArgs*>(
        [weak](ICoreWebView2*, ICoreWebView2WebMessageReceivedEventArgs* args) -> HRESULT {
            auto locked = weak.lock();
            if (!locked || locked->destroyed || !args) return S_OK;

            CoTaskMemWstr source;
            if (FAILED(args->get_Source(source.Put())) || !source.ptr || !IsReaderOriginUrl(source.ptr)) {
                return S_OK;
            }
            CoTaskMemWstr msg;
            if (SUCCEEDED(args->TryGetWebMessageAsString(msg.Put())) && msg.ptr) {
                NotifyWebMessage(locked->handle, msg.ptr);
            }
            return S_OK;
        });
    inst->webview->add_WebMessageReceived(webMessageHandler.Get(), &token);

    // Notify JVM when navigation finishes or SPA history changes.
    auto navCompletedHandler = MakeCallback2<
        ICoreWebView2NavigationCompletedEventHandler,
        ICoreWebView2*,
        ICoreWebView2NavigationCompletedEventArgs*>(
        [weak](ICoreWebView2* sender, ICoreWebView2NavigationCompletedEventArgs* args) -> HRESULT {
            auto locked = weak.lock();
            if (!locked || locked->destroyed || !sender || !args) return S_OK;

            BOOL ok = FALSE;
            args->get_IsSuccess(&ok);
            CoTaskMemWstr src;
            sender->get_Source(src.Put());
            NotifyNavigationCompleted(locked->handle, src.ptr ? std::wstring(src.ptr) : std::wstring(), ok == TRUE);
            return S_OK;
        });
    inst->webview->add_NavigationCompleted(navCompletedHandler.Get(), &token);

    auto historyHandler = MakeCallback2<
        ICoreWebView2HistoryChangedEventHandler,
        ICoreWebView2*,
        IUnknown*>(
        [weak](ICoreWebView2* sender, IUnknown*) -> HRESULT {
            auto locked = weak.lock();
            if (!locked || locked->destroyed || !sender) return S_OK;

            CoTaskMemWstr src;
            if (SUCCEEDED(sender->get_Source(src.Put())) && src.ptr) {
                NotifyHistoryChanged(locked->handle, src.ptr);
            }
            return S_OK;
        });
    inst->webview->add_HistoryChanged(historyHandler.Get(), &token);

    // Register window.honmani shim first, followed by all ReaderPolicy document-start scripts in order.
    inst->webview->AddScriptToExecuteOnDocumentCreated(kHonmaniShimScript, nullptr);
    for (const auto& script : inst->documentStartScripts) {
        if (!script.empty()) {
            inst->webview->AddScriptToExecuteOnDocumentCreated(script.c_str(), nullptr);
        }
    }

    NotifyWebViewReady(inst->handle, true, L"");

    if (!inst->startUrl.empty() && IsReaderOriginUrl(inst->startUrl)) {
        inst->webview->Navigate(inst->startUrl.c_str());
    }
}

void CreateWebViewOnSta(const std::shared_ptr<WebViewInstance>& inst) {
    if (inst->destroyed) return;
    if (!inst->parentHwnd || !IsWindow(inst->parentHwnd)) {
        NotifyWebViewReady(inst->handle, false, L"Invalid parent window handle");
        return;
    }

    auto envHandler = MakeCallback2<
        ICoreWebView2CreateCoreWebView2EnvironmentCompletedHandler,
        HRESULT,
        ICoreWebView2Environment*>(
        [inst](HRESULT result, ICoreWebView2Environment* env) -> HRESULT {
            if (inst->destroyed) return S_OK;
            if (FAILED(result) || !env) {
                NotifyWebViewReady(inst->handle, false, L"WebView2 environment failed: " + FormatHResult(result));
                return S_OK;
            }
            inst->environment = ComPtr<ICoreWebView2Environment>(env);
            inst->environment->AddRef();

            auto ctrlHandler = MakeCallback2<
                ICoreWebView2CreateCoreWebView2ControllerCompletedHandler,
                HRESULT,
                ICoreWebView2Controller*>(
                [inst](HRESULT ctrlResult, ICoreWebView2Controller* controller) -> HRESULT {
                    if (inst->destroyed) {
                        if (controller) controller->Close();
                        return S_OK;
                    }
                    if (FAILED(ctrlResult) || !controller) {
                        NotifyWebViewReady(inst->handle, false, L"WebView2 controller failed: " + FormatHResult(ctrlResult));
                        return S_OK;
                    }
                    inst->controller = ComPtr<ICoreWebView2Controller>(controller);
                    inst->controller->AddRef();

                    HRESULT hr = inst->controller->get_CoreWebView2(inst->webview.ReleaseAndGetAddressOf());
                    if (FAILED(hr) || !inst->webview) {
                        NotifyWebViewReady(inst->handle, false, L"CoreWebView2 unavailable: " + FormatHResult(hr));
                        return S_OK;
                    }
                    ConfigureWebViewOnSta(inst);
                    return S_OK;
                });

            HRESULT hr = inst->environment->CreateCoreWebView2Controller(inst->parentHwnd, ctrlHandler.Get());
            if (FAILED(hr)) {
                NotifyWebViewReady(inst->handle, false, L"CreateCoreWebView2Controller failed: " + FormatHResult(hr));
            }
            return S_OK;
        });

    LPCWSTR folder = inst->userDataFolder.empty() ? nullptr : inst->userDataFolder.c_str();
    // Crash dumps can hold text of the open book: they stay on this computer.
    auto options = Microsoft::WRL::Make<CoreWebView2EnvironmentOptions>();
    if (options) options->put_IsCustomCrashReportingEnabled(TRUE);
    HRESULT hr = CreateCoreWebView2EnvironmentWithOptions(nullptr, folder, options.Get(), envHandler.Get());
    if (FAILED(hr)) {
        NotifyWebViewReady(inst->handle, false, L"CreateCoreWebView2EnvironmentWithOptions failed: " + FormatHResult(hr));
    }
}

// ---------------------------------------------------------------------------
// 2. Windows OneCore + SAPI5 TTS
// ---------------------------------------------------------------------------

long RateToSapi(double rate) {
    double clamped = std::clamp(rate, 0.33, 3.0);
    double sapi = 10.0 * std::log(clamped) / std::log(3.0);
    long rounded = static_cast<long>(std::llround(sapi));
    return std::clamp(rounded, -10L, 10L);
}

void EnumerateJapaneseTokensFromCategory(
    LPCWSTR categoryId,
    std::unordered_set<std::wstring>& seenIds,
    std::vector<std::pair<std::wstring, std::wstring>>& outVoices) {
    ComPtr<ISpObjectTokenCategory> category;
    if (FAILED(CoCreateInstance(
            CLSID_SpObjectTokenCategory,
            nullptr,
            CLSCTX_ALL,
            IID_ISpObjectTokenCategory,
            reinterpret_cast<void**>(category.ReleaseAndGetAddressOf()))) || !category) {
        return;
    }
    if (FAILED(category->SetId(categoryId, FALSE))) return;

    ComPtr<IEnumSpObjectTokens> enumerator;
    if (FAILED(category->EnumTokens(L"Language=411", nullptr, enumerator.ReleaseAndGetAddressOf())) || !enumerator) {
        return;
    }

    ULONG count = 0;
    if (FAILED(enumerator->GetCount(&count))) return;
    for (ULONG i = 0; i < count; ++i) {
        ComPtr<ISpObjectToken> token;
        ULONG fetched = 0;
        if (FAILED(enumerator->Next(1, token.ReleaseAndGetAddressOf(), &fetched)) || fetched == 0 || !token) {
            break;
        }
        CoTaskMemWstr id;
        if (FAILED(token->GetId(id.Put())) || !id.ptr) continue;
        std::wstring tokenId(id.ptr);
        if (!seenIds.insert(tokenId).second) continue;

        CoTaskMemWstr desc;
        std::wstring displayName;
        if (SUCCEEDED(token->GetStringValue(nullptr, desc.Put())) && desc.ptr && desc.ptr[0] != L'\0') {
            displayName = desc.ptr;
        } else {
            CoTaskMemWstr nameVal;
            if (SUCCEEDED(token->GetStringValue(L"Name", nameVal.Put())) && nameVal.ptr) {
                displayName = nameVal.ptr;
            } else {
                displayName = tokenId;
            }
        }
        outVoices.emplace_back(std::move(tokenId), std::move(displayName));
    }
}

ComPtr<ISpObjectToken> ResolveJapaneseVoiceToken(const std::wstring& requestedVoiceId) {
    if (!requestedVoiceId.empty()) {
        ComPtr<ISpObjectToken> direct;
        if (SUCCEEDED(CoCreateInstance(
                CLSID_SpObjectToken,
                nullptr,
                CLSCTX_ALL,
                IID_ISpObjectToken,
                reinterpret_cast<void**>(direct.ReleaseAndGetAddressOf()))) && direct) {
            if (SUCCEEDED(direct->SetId(nullptr, requestedVoiceId.c_str(), FALSE))) {
                return direct;
            }
        }
    }

    // Prefer OneCore Japanese voices first, then fall back to classic SAPI5 Japanese voices.
    std::unordered_set<std::wstring> seen;
    std::vector<std::pair<std::wstring, std::wstring>> voices;
    EnumerateJapaneseTokensFromCategory(kOneCoreVoicesCategory, seen, voices);
    if (voices.empty()) {
        EnumerateJapaneseTokensFromCategory(SPCAT_VOICES, seen, voices);
    }
    if (voices.empty()) return {};

    ComPtr<ISpObjectToken> fallback;
    if (SUCCEEDED(CoCreateInstance(
            CLSID_SpObjectToken,
            nullptr,
            CLSCTX_ALL,
            IID_ISpObjectToken,
            reinterpret_cast<void**>(fallback.ReleaseAndGetAddressOf()))) && fallback) {
        if (SUCCEEDED(fallback->SetId(nullptr, voices.front().first.c_str(), FALSE))) {
            return fallback;
        }
    }
    return {};
}

class TtsWorker {
public:
    static TtsWorker& Instance() {
        static TtsWorker* worker = new TtsWorker();  // Never destroyed, see g_webviews.
        return *worker;
    }

    void Speak(std::wstring voiceId, std::wstring text, double rate, jlong requestId) {
        EnsureStarted();
        uint64_t gen = generation_.load(std::memory_order_acquire);
        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (stopping_.load(std::memory_order_acquire)) return;
            queue_.push_back(Request{std::move(voiceId), std::move(text), rate, requestId, gen});
        }
        cv_.notify_one();
    }

    void Stop() {
        generation_.fetch_add(1, std::memory_order_acq_rel);
        std::deque<Request> dropped;
        {
            std::lock_guard<std::mutex> lock(mutex_);
            dropped.swap(queue_);
        }
        cv_.notify_one();
        for (const auto& req : dropped) {
            NotifyTtsDone(req.requestId, false);
        }
    }

    void Shutdown() {
        generation_.fetch_add(1, std::memory_order_acq_rel);
        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (!started_) return;
            stopping_.store(true, std::memory_order_release);
            queue_.clear();
        }
        cv_.notify_all();
        if (thread_.joinable()) thread_.join();
    }

private:
    struct Request {
        std::wstring voiceId;
        std::wstring text;
        double rate;
        jlong requestId;
        uint64_t gen;
    };

    void EnsureStarted() {
        std::lock_guard<std::mutex> lock(mutex_);
        if (started_) return;
        started_ = true;
        thread_ = std::thread([this]() { Run(); });
    }

    void Run() {
        ComInitGuard com(COINIT_APARTMENTTHREADED);
        ComPtr<ISpVoice> voice;

        for (;;) {
            Request req{};
            {
                std::unique_lock<std::mutex> lock(mutex_);
                cv_.wait(lock, [this]() { return stopping_.load(std::memory_order_acquire) || !queue_.empty(); });
                if (stopping_.load(std::memory_order_acquire)) break;
                req = std::move(queue_.front());
                queue_.pop_front();
            }

            if (req.gen != generation_.load(std::memory_order_acquire)) {
                NotifyTtsDone(req.requestId, false);
                continue;
            }

            if (!voice) {
                CoCreateInstance(
                    CLSID_SpVoice,
                    nullptr,
                    CLSCTX_ALL,
                    IID_ISpVoice,
                    reinterpret_cast<void**>(voice.ReleaseAndGetAddressOf()));
            }
            if (!voice) {
                NotifyTtsDone(req.requestId, false);
                continue;
            }

            ComPtr<ISpObjectToken> token = ResolveJapaneseVoiceToken(req.voiceId);
            if (!token) {
                NotifyTtsDone(req.requestId, false);
                continue;
            }
            voice->SetVoice(token.Get());
            voice->SetRate(RateToSapi(req.rate));

            HRESULT hr = voice->Speak(req.text.c_str(), SPF_ASYNC | SPF_IS_NOT_XML, nullptr);
            if (FAILED(hr)) {
                NotifyTtsDone(req.requestId, false);
                continue;
            }

            bool completed = false;
            for (;;) {
                if (stopping_.load(std::memory_order_acquire) || req.gen != generation_.load(std::memory_order_acquire)) {
                    voice->Speak(L"", SPF_ASYNC | SPF_PURGEBEFORESPEAK, nullptr);
                    completed = false;
                    break;
                }
                HRESULT waitHr = voice->WaitUntilDone(25);
                if (waitHr == S_OK) {
                    completed = (req.gen == generation_.load(std::memory_order_acquire));
                    break;
                }
                if (waitHr != S_FALSE) {
                    completed = false;
                    break;
                }
            }
            NotifyTtsDone(req.requestId, completed);
        }

        if (voice) {
            voice->Speak(L"", SPF_ASYNC | SPF_PURGEBEFORESPEAK, nullptr);
            voice.Reset();
        }
    }

    std::mutex mutex_;
    std::condition_variable cv_;
    std::deque<Request> queue_;
    std::thread thread_;
    std::atomic<uint64_t> generation_{0};
    bool started_ = false;
    std::atomic<bool> stopping_{false};
};

// ---------------------------------------------------------------------------
// 3. Windows Media Foundation audio (IMFMediaEngine)
// ---------------------------------------------------------------------------

std::atomic<bool> g_mfStarted{false};
std::mutex g_mfMutex;

// Keeps a COM MTA apartment alive for the lifetime of Media Foundation instances so CoUninitialize()
// on short-lived JNI calling threads cannot tear down the process MTA while players are active.
class MtaKeeper {
public:
    static MtaKeeper& Instance() {
        static MtaKeeper* keeper = new MtaKeeper();  // Never destroyed, see g_webviews.
        return *keeper;
    }

    void EnsureStarted() {
        std::unique_lock<std::mutex> lock(mutex_);
        if (started_) return;
        started_ = true;
        ready_ = false;
        stop_ = false;
        thread_ = std::thread([this]() {
            ComInitGuard com(COINIT_MULTITHREADED);
            {
                std::lock_guard<std::mutex> inner(mutex_);
                ready_ = true;
            }
            cv_.notify_all();
            std::unique_lock<std::mutex> waitLock(mutex_);
            cv_.wait(waitLock, [this]() { return stop_; });
        });
        cv_.wait(lock, [this]() { return ready_; });
    }

    void Shutdown() {
        {
            std::lock_guard<std::mutex> lock(mutex_);
            if (!started_) return;
            stop_ = true;
        }
        cv_.notify_all();
        if (thread_.joinable()) thread_.join();
        std::lock_guard<std::mutex> lock(mutex_);
        started_ = false;
    }

private:
    std::mutex mutex_;
    std::condition_variable cv_;
    std::thread thread_;
    bool started_ = false;
    bool ready_ = false;
    bool stop_ = false;
};

bool EnsureMediaFoundationStarted() {
    if (g_mfStarted.load(std::memory_order_acquire)) return true;
    std::lock_guard<std::mutex> lock(g_mfMutex);
    if (g_mfStarted.load(std::memory_order_relaxed)) return true;
    MtaKeeper::Instance().EnsureStarted();
    HRESULT hr = MFStartup(MF_VERSION, MFSTARTUP_LITE);
    if (FAILED(hr)) {
        hr = MFStartup(MF_VERSION, MFSTARTUP_FULL);
    }
    if (SUCCEEDED(hr)) {
        g_mfStarted.store(true, std::memory_order_release);
        return true;
    }
    return false;
}

class MediaEngineNotify final : public IMFMediaEngineNotify {
public:
    explicit MediaEngineNotify(jlong handle) : handle_(handle) {}

    ULONG STDMETHODCALLTYPE AddRef() override {
        return static_cast<ULONG>(refCount_.fetch_add(1, std::memory_order_relaxed) + 1);
    }

    ULONG STDMETHODCALLTYPE Release() override {
        ULONG next = static_cast<ULONG>(refCount_.fetch_sub(1, std::memory_order_acq_rel) - 1);
        if (next == 0) delete this;
        return next;
    }

    HRESULT STDMETHODCALLTYPE QueryInterface(REFIID riid, void** ppvObject) override {
        if (!ppvObject) return E_POINTER;
        if (riid == IID_IUnknown || riid == __uuidof(IMFMediaEngineNotify)) {
            *ppvObject = static_cast<IMFMediaEngineNotify*>(this);
            AddRef();
            return S_OK;
        }
        *ppvObject = nullptr;
        return E_NOINTERFACE;
    }

    HRESULT STDMETHODCALLTYPE EventNotify(DWORD event, DWORD_PTR param1, DWORD) override {
        if (closed_.load(std::memory_order_acquire)) return S_OK;
        switch (event) {
            case MF_MEDIA_ENGINE_EVENT_LOADEDMETADATA:
            case MF_MEDIA_ENGINE_EVENT_CANPLAY:
                if (!notifiedReady_.exchange(true, std::memory_order_acq_rel)) {
                    NotifyAudioReady(handle_);
                }
                break;
            case MF_MEDIA_ENGINE_EVENT_ENDED:
                NotifyAudioEnded(handle_);
                break;
            case MF_MEDIA_ENGINE_EVENT_ERROR:
                NotifyAudioError(handle_, static_cast<jint>(param1));
                break;
            default:
                break;
        }
        return S_OK;
    }

    void ResetReady() {
        notifiedReady_.store(false, std::memory_order_release);
    }

    void Close() {
        closed_.store(true, std::memory_order_release);
    }

private:
    std::atomic<long> refCount_{1};
    jlong handle_;
    std::atomic<bool> notifiedReady_{false};
    std::atomic<bool> closed_{false};
};

struct AudioInstance {
    jlong handle = 0;
    std::mutex mutex;
    ComPtr<IMFMediaEngine> engine;
    ComPtr<MediaEngineNotify> notify;
};

std::mutex g_audioMutex;
std::atomic<jlong> g_nextAudioHandle{1};
std::unordered_map<jlong, std::shared_ptr<AudioInstance>>& g_audioPlayers =
    *new std::unordered_map<jlong, std::shared_ptr<AudioInstance>>();  // Never destroyed, see g_webviews.

std::shared_ptr<AudioInstance> FindAudioPlayer(jlong handle) {
    std::lock_guard<std::mutex> lock(g_audioMutex);
    auto it = g_audioPlayers.find(handle);
    return it != g_audioPlayers.end() ? it->second : nullptr;
}

std::wstring PathToMediaUri(const std::wstring& uriOrPath) {
    if (StartsWithIgnoreCase(uriOrPath, L"http://") ||
        StartsWithIgnoreCase(uriOrPath, L"https://")) {
        return {};
    }
    if (StartsWithIgnoreCase(uriOrPath, L"file://")) {
        return uriOrPath;
    }
    DWORD urlLen = 0;
    HRESULT hr = UrlCreateFromPathW(uriOrPath.c_str(), nullptr, &urlLen, 0);
    if (hr == E_POINTER && urlLen > 0) {
        std::wstring url(urlLen, L'\0');
        if (SUCCEEDED(UrlCreateFromPathW(uriOrPath.c_str(), url.data(), &urlLen, 0))) {
            url.resize(urlLen);
            return url;
        }
    }
    return uriOrPath;
}

}  // namespace

// ---------------------------------------------------------------------------
// JNI Lifecycle
// ---------------------------------------------------------------------------

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void*) {
    g_jvm = vm;
    return JNI_VERSION_1_8;
}

JNIEXPORT void JNICALL JNI_OnUnload(JavaVM*, void*) {
    TtsWorker::Instance().Shutdown();

    // Drain and close all remaining WebView2 COM objects on the STA thread before OleUninitialize().
    std::vector<std::shared_ptr<WebViewInstance>> remainingWebViews;
    {
        std::lock_guard<std::mutex> lock(g_webviewsMutex);
        remainingWebViews.reserve(g_webviews.size());
        for (auto& kv : g_webviews) {
            remainingWebViews.push_back(std::move(kv.second));
        }
        g_webviews.clear();
    }
    if (!remainingWebViews.empty()) {
        auto doneMutex = std::make_shared<std::mutex>();
        auto doneCv = std::make_shared<std::condition_variable>();
        auto doneFlag = std::make_shared<bool>(false);
        WebViewStaDispatcher::Instance().Post([views = std::move(remainingWebViews), doneMutex, doneCv, doneFlag]() {
            for (auto& inst : views) {
                if (!inst) continue;
                inst->destroyed = true;
                if (inst->controller) {
                    inst->controller->put_IsVisible(FALSE);
                    inst->controller->Close();
                }
                inst->webview.Reset();
                inst->controller.Reset();
                inst->environment.Reset();
            }
            {
                std::lock_guard<std::mutex> lock(*doneMutex);
                *doneFlag = true;
            }
            doneCv->notify_all();
        });
        std::unique_lock<std::mutex> lock(*doneMutex);
        doneCv->wait_for(lock, std::chrono::seconds(2), [doneFlag]() { return *doneFlag; });
    }
    WebViewStaDispatcher::Instance().Shutdown();

    {
        std::lock_guard<std::mutex> lock(g_audioMutex);
        for (auto& kv : g_audioPlayers) {
            std::lock_guard<std::mutex> ilock(kv.second->mutex);
            if (kv.second->notify) kv.second->notify->Close();
            if (kv.second->engine) kv.second->engine->Shutdown();
            kv.second->engine.Reset();
            kv.second->notify.Reset();
        }
        g_audioPlayers.clear();
    }

    if (g_mfStarted.exchange(false, std::memory_order_acq_rel)) {
        MFShutdown();
    }
    MtaKeeper::Instance().Shutdown();
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_nativeInit(JNIEnv* env, jclass clazz) {
    try {
        if (g_bridgeClass) {
            env->DeleteGlobalRef(g_bridgeClass);
            g_bridgeClass = nullptr;
        }
        g_bridgeClass = static_cast<jclass>(env->NewGlobalRef(clazz));
        if (!g_bridgeClass) return JNI_FALSE;

        g_onWebViewReady = env->GetStaticMethodID(g_bridgeClass, "onWebViewReady", "(JZLjava/lang/String;)V");
        g_onAssetRequest = env->GetStaticMethodID(g_bridgeClass, "onAssetRequest", "(JLjava/lang/String;)[Ljava/lang/Object;");
        g_onWebMessage = env->GetStaticMethodID(g_bridgeClass, "onWebMessage", "(JLjava/lang/String;)V");
        g_onExternalNavigation = env->GetStaticMethodID(g_bridgeClass, "onExternalNavigation", "(JLjava/lang/String;)V");
        g_onNavigationCompleted = env->GetStaticMethodID(g_bridgeClass, "onNavigationCompleted", "(JLjava/lang/String;Z)V");
        g_onHistoryChanged = env->GetStaticMethodID(g_bridgeClass, "onHistoryChanged", "(JLjava/lang/String;)V");
        g_onEvalResult = env->GetStaticMethodID(g_bridgeClass, "onEvalResult", "(JLjava/lang/String;)V");
        g_onTtsDone = env->GetStaticMethodID(g_bridgeClass, "onTtsDone", "(JZ)V");
        g_onAudioReady = env->GetStaticMethodID(g_bridgeClass, "onAudioReady", "(J)V");
        g_onAudioEnded = env->GetStaticMethodID(g_bridgeClass, "onAudioEnded", "(J)V");
        g_onAudioError = env->GetStaticMethodID(g_bridgeClass, "onAudioError", "(JI)V");

        jclass intClass = env->FindClass("java/lang/Integer");
        if (intClass) {
            g_integerIntValue = env->GetMethodID(intClass, "intValue", "()I");
            env->DeleteLocalRef(intClass);
        }

        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return JNI_FALSE;
        }
        bool ok = g_onWebViewReady && g_onAssetRequest && g_onWebMessage &&
                  g_onExternalNavigation && g_onNavigationCompleted && g_onHistoryChanged &&
                  g_onEvalResult && g_onTtsDone && g_onAudioReady &&
                  g_onAudioEnded && g_onAudioError && g_integerIntValue;
        return ok ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

// ---------------------------------------------------------------------------
// WebView2 JNI entrypoints
// ---------------------------------------------------------------------------

JNIEXPORT jlong JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewCreate(
    JNIEnv* env,
    jclass,
    jlong handle,
    jlong hwnd,
    jstring userDataFolder,
    jstring startUrl,
    jobjectArray documentStartScripts,
    jint width,
    jint height,
    jboolean visible) {
    try {
        if (handle <= 0 || hwnd == 0) return 0;
        if (!WebViewStaDispatcher::Instance().EnsureStarted()) return 0;

        auto inst = std::make_shared<WebViewInstance>();
        inst->handle = handle;
        inst->parentHwnd = reinterpret_cast<HWND>(static_cast<intptr_t>(hwnd));
        inst->userDataFolder = JStringToWString(env, userDataFolder);
        inst->startUrl = JStringToWString(env, startUrl);
        inst->bounds = RECT{0, 0, std::max<LONG>(0, width), std::max<LONG>(0, height)};
        inst->visible = (visible == JNI_TRUE);

        if (documentStartScripts) {
            jsize count = env->GetArrayLength(documentStartScripts);
            inst->documentStartScripts.reserve(static_cast<size_t>(count));
            for (jsize i = 0; i < count; ++i) {
                auto elem = static_cast<jstring>(env->GetObjectArrayElement(documentStartScripts, i));
                if (elem) {
                    inst->documentStartScripts.push_back(JStringToWString(env, elem));
                    env->DeleteLocalRef(elem);
                }
            }
        }

        {
            std::lock_guard<std::mutex> lock(g_webviewsMutex);
            g_webviews[inst->handle] = inst;
        }

        WebViewStaDispatcher::Instance().Post([inst]() { CreateWebViewOnSta(inst); });
        return inst->handle;
    } catch (...) {
        return 0;
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewNavigate(
    JNIEnv* env,
    jclass,
    jlong handle,
    jstring url) {
    try {
        auto inst = FindWebView(handle);
        if (!inst) return;
        std::wstring target = JStringToWString(env, url);
        if (!IsReaderOriginUrl(target)) return;
        WebViewStaDispatcher::Instance().Post([inst, target = std::move(target)]() {
            if (!inst->destroyed && inst->webview) {
                inst->webview->Navigate(target.c_str());
            }
        });
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewEvalJs(
    JNIEnv* env,
    jclass,
    jlong handle,
    jstring script,
    jlong evalId) {
    try {
        auto inst = FindWebView(handle);
        if (!inst) {
            if (evalId > 0) NotifyEvalResult(evalId, nullptr);
            return;
        }
        std::wstring code = JStringToWString(env, script);
        WebViewStaDispatcher::Instance().Post([inst, code = std::move(code), evalId]() {
            if (inst->destroyed || !inst->webview) {
                if (evalId > 0) NotifyEvalResult(evalId, nullptr);
                return;
            }
            if (evalId > 0) {
                auto cb = MakeCallback2<
                    ICoreWebView2ExecuteScriptCompletedHandler,
                    HRESULT,
                    LPCWSTR>(
                    [evalId](HRESULT hr, LPCWSTR resultJson) -> HRESULT {
                        NotifyEvalResult(evalId, SUCCEEDED(hr) ? resultJson : nullptr);
                        return S_OK;
                    });
                HRESULT hr = inst->webview->ExecuteScript(code.c_str(), cb.Get());
                if (FAILED(hr)) {
                    NotifyEvalResult(evalId, nullptr);
                }
            } else {
                inst->webview->ExecuteScript(code.c_str(), nullptr);
            }
        });
    } catch (...) {
        if (evalId > 0) NotifyEvalResult(evalId, nullptr);
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewPostMessage(
    JNIEnv* env,
    jclass,
    jlong handle,
    jstring json) {
    try {
        auto inst = FindWebView(handle);
        if (!inst) return;
        std::wstring payload = JStringToWString(env, json);
        WebViewStaDispatcher::Instance().Post([inst, payload = std::move(payload)]() {
            if (!inst->destroyed && inst->webview) {
                inst->webview->PostWebMessageAsString(payload.c_str());
            }
        });
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewResize(
    JNIEnv*,
    jclass,
    jlong handle,
    jint x,
    jint y,
    jint width,
    jint height) {
    try {
        auto inst = FindWebView(handle);
        if (!inst) return;
        RECT bounds{
            x,
            y,
            x + std::max<LONG>(0, width),
            y + std::max<LONG>(0, height),
        };
        WebViewStaDispatcher::Instance().Post([inst, bounds]() {
            inst->bounds = bounds;
            if (!inst->destroyed && inst->controller) {
                inst->controller->put_Bounds(bounds);
            }
        });
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewSetVisible(
    JNIEnv*,
    jclass,
    jlong handle,
    jboolean visible) {
    try {
        auto inst = FindWebView(handle);
        if (!inst) return;
        bool vis = (visible == JNI_TRUE);
        WebViewStaDispatcher::Instance().Post([inst, vis]() {
            const bool shown = vis && !inst->visible;
            inst->visible = vis;
            if (!inst->destroyed && inst->controller) {
                inst->controller->put_IsVisible(vis ? TRUE : FALSE);
                // Arrow keys, Space and Escape work at once, without a click into the book first.
                if (shown) inst->controller->MoveFocus(COREWEBVIEW2_MOVE_FOCUS_REASON_PROGRAMMATIC);
            }
        });
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewFocus(
    JNIEnv*,
    jclass,
    jlong handle) {
    try {
        auto inst = FindWebView(handle);
        if (!inst) return;
        WebViewStaDispatcher::Instance().Post([inst]() {
            if (!inst->destroyed && inst->controller && inst->visible) {
                inst->controller->MoveFocus(COREWEBVIEW2_MOVE_FOCUS_REASON_PROGRAMMATIC);
            }
        });
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_webviewDestroy(
    JNIEnv*,
    jclass,
    jlong handle) {
    try {
        std::shared_ptr<WebViewInstance> inst;
        {
            std::lock_guard<std::mutex> lock(g_webviewsMutex);
            auto it = g_webviews.find(handle);
            if (it == g_webviews.end()) return;
            inst = std::move(it->second);
            g_webviews.erase(it);
        }
        WebViewStaDispatcher::Instance().Post([inst]() {
            inst->destroyed = true;
            if (inst->controller) {
                inst->controller->put_IsVisible(FALSE);
                inst->controller->Close();
            }
            inst->webview.Reset();
            inst->controller.Reset();
            inst->environment.Reset();
        });
    } catch (...) {
    }
}

// ---------------------------------------------------------------------------
// Windows OneCore + SAPI5 TTS JNI entrypoints
// ---------------------------------------------------------------------------

JNIEXPORT jobjectArray JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_ttsListVoices(JNIEnv* env, jclass) {
    try {
        ComInitGuard com(COINIT_APARTMENTTHREADED);
        std::unordered_set<std::wstring> seen;
        std::vector<std::pair<std::wstring, std::wstring>> voices;
        EnumerateJapaneseTokensFromCategory(kOneCoreVoicesCategory, seen, voices);
        EnumerateJapaneseTokensFromCategory(SPCAT_VOICES, seen, voices);

        jclass stringClass = env->FindClass("java/lang/String");
        if (!stringClass) return nullptr;
        jobjectArray result = env->NewObjectArray(static_cast<jsize>(voices.size() * 2), stringClass, nullptr);
        env->DeleteLocalRef(stringClass);
        if (!result) return nullptr;

        for (size_t i = 0; i < voices.size(); ++i) {
            jstring jId = WStringToJString(env, voices[i].first);
            jstring jName = WStringToJString(env, voices[i].second);
            env->SetObjectArrayElement(result, static_cast<jsize>(i * 2), jId);
            env->SetObjectArrayElement(result, static_cast<jsize>(i * 2 + 1), jName);
            env->DeleteLocalRef(jId);
            env->DeleteLocalRef(jName);
        }
        return result;
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_ttsSpeak(
    JNIEnv* env,
    jclass,
    jstring voiceId,
    jstring text,
    jdouble rate,
    jlong requestId) {
    try {
        std::wstring vId = JStringToWString(env, voiceId);
        std::wstring body = JStringToWString(env, text);
        TtsWorker::Instance().Speak(std::move(vId), std::move(body), rate, requestId);
    } catch (...) {
        NotifyTtsDone(requestId, false);
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_ttsStop(JNIEnv*, jclass) {
    try {
        TtsWorker::Instance().Stop();
    } catch (...) {
    }
}

JNIEXPORT jboolean JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_ttsSynthesizeWav(
    JNIEnv* env,
    jclass,
    jstring voiceId,
    jstring text,
    jdouble rate,
    jstring outputPath) {
    try {
        ComInitGuard com(COINIT_APARTMENTTHREADED);
        std::wstring vId = JStringToWString(env, voiceId);
        std::wstring body = JStringToWString(env, text);
        std::wstring path = JStringToWString(env, outputPath);
        if (body.empty() || path.empty()) return JNI_FALSE;

        ComPtr<ISpVoice> voice;
        if (FAILED(CoCreateInstance(
                CLSID_SpVoice,
                nullptr,
                CLSCTX_ALL,
                IID_ISpVoice,
                reinterpret_cast<void**>(voice.ReleaseAndGetAddressOf()))) || !voice) {
            return JNI_FALSE;
        }

        ComPtr<ISpObjectToken> token = ResolveJapaneseVoiceToken(vId);
        if (!token) return JNI_FALSE;
        if (FAILED(voice->SetVoice(token.Get()))) return JNI_FALSE;
        voice->SetRate(RateToSapi(rate));

        ComPtr<ISpStream> stream;
        if (FAILED(CoCreateInstance(
                CLSID_SpStream,
                nullptr,
                CLSCTX_ALL,
                IID_ISpStream,
                reinterpret_cast<void**>(stream.ReleaseAndGetAddressOf()))) || !stream) {
            return JNI_FALSE;
        }

        // SAFT22kHz16BitMonoPCM
        WAVEFORMATEX wfx{};
        wfx.wFormatTag = WAVE_FORMAT_PCM;
        wfx.nChannels = 1;
        wfx.nSamplesPerSec = 22050;
        wfx.wBitsPerSample = 16;
        wfx.nBlockAlign = static_cast<WORD>(wfx.nChannels * (wfx.wBitsPerSample / 8));
        wfx.nAvgBytesPerSec = wfx.nSamplesPerSec * wfx.nBlockAlign;
        wfx.cbSize = 0;

        HRESULT hr = stream->BindToFile(
            path.c_str(),
            SPFM_CREATE_ALWAYS,
            &SPDFID_WaveFormatEx,
            &wfx,
            0);
        if (FAILED(hr)) return JNI_FALSE;

        hr = voice->SetOutput(stream.Get(), TRUE);
        if (SUCCEEDED(hr)) {
            hr = voice->Speak(body.c_str(), SPF_IS_NOT_XML, nullptr);
            voice->SetOutput(nullptr, FALSE);
        }
        stream->Close();
        return SUCCEEDED(hr) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

// ---------------------------------------------------------------------------
// Windows Media Foundation audio (IMFMediaEngine) JNI entrypoints
// ---------------------------------------------------------------------------

JNIEXPORT jlong JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioCreate(JNIEnv*, jclass) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        if (!EnsureMediaFoundationStarted()) return 0;

        jlong handle = g_nextAudioHandle.fetch_add(1, std::memory_order_relaxed);
        ComPtr<IMFMediaEngineClassFactory> factory;
        if (FAILED(CoCreateInstance(
                CLSID_MFMediaEngineClassFactory,
                nullptr,
                CLSCTX_INPROC_SERVER,
                IID_PPV_ARGS(factory.ReleaseAndGetAddressOf()))) || !factory) {
            return 0;
        }

        ComPtr<IMFAttributes> attrs;
        if (FAILED(MFCreateAttributes(attrs.ReleaseAndGetAddressOf(), 1)) || !attrs) {
            return 0;
        }

        ComPtr<MediaEngineNotify> notify(new MediaEngineNotify(handle));
        if (FAILED(attrs->SetUnknown(MF_MEDIA_ENGINE_CALLBACK, notify.Get()))) {
            return 0;
        }

        ComPtr<IMFMediaEngine> engine;
        if (FAILED(factory->CreateInstance(
                MF_MEDIA_ENGINE_AUDIOONLY,
                attrs.Get(),
                engine.ReleaseAndGetAddressOf())) || !engine) {
            return 0;
        }

        auto inst = std::make_shared<AudioInstance>();
        inst->handle = handle;
        inst->engine = std::move(engine);
        inst->notify = std::move(notify);

        {
            std::lock_guard<std::mutex> lock(g_audioMutex);
            g_audioPlayers[handle] = std::move(inst);
        }
        return handle;
    } catch (...) {
        return 0;
    }
}

JNIEXPORT jboolean JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioLoad(
    JNIEnv* env,
    jclass,
    jlong handle,
    jstring uriOrPath) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return JNI_FALSE;
        std::wstring uri = PathToMediaUri(JStringToWString(env, uriOrPath));
        if (uri.empty()) return JNI_FALSE;

        std::lock_guard<std::mutex> lock(inst->mutex);
        if (!inst->engine) return JNI_FALSE;
        if (inst->notify) inst->notify->ResetReady();

        BSTR bstr = SysAllocStringLen(uri.data(), static_cast<UINT>(uri.size()));
        if (!bstr) return JNI_FALSE;
        HRESULT hr = inst->engine->SetSource(bstr);
        SysFreeString(bstr);
        if (FAILED(hr)) return JNI_FALSE;
        hr = inst->engine->Load();
        return SUCCEEDED(hr) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioPlay(JNIEnv*, jclass, jlong handle) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return JNI_FALSE;
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (!inst->engine) return JNI_FALSE;
        return SUCCEEDED(inst->engine->Play()) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        return JNI_FALSE;
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioPause(JNIEnv*, jclass, jlong handle) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return;
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (inst->engine) inst->engine->Pause();
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioSeek(JNIEnv*, jclass, jlong handle, jlong positionMs) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return;
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (inst->engine) {
            double sec = static_cast<double>(std::max<jlong>(0, positionMs)) / 1000.0;
            inst->engine->SetCurrentTime(sec);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioSetRate(JNIEnv*, jclass, jlong handle, jdouble rate) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return;
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (inst->engine) {
            double clamped = std::clamp(rate, 0.25, 4.0);
            inst->engine->SetDefaultPlaybackRate(clamped);
            inst->engine->SetPlaybackRate(clamped);
        }
    } catch (...) {
    }
}

JNIEXPORT jlong JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioGetPositionMs(JNIEnv*, jclass, jlong handle) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return 0;
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (!inst->engine) return 0;
        double sec = inst->engine->GetCurrentTime();
        if (!std::isfinite(sec) || sec < 0.0) return 0;
        return static_cast<jlong>(sec * 1000.0);
    } catch (...) {
        return 0;
    }
}

JNIEXPORT jlong JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioGetDurationMs(JNIEnv*, jclass, jlong handle) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return -1;
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (!inst->engine) return -1;
        double sec = inst->engine->GetDuration();
        if (!std::isfinite(sec) || sec <= 0.0) return -1;
        return static_cast<jlong>(sec * 1000.0);
    } catch (...) {
        return -1;
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioStop(JNIEnv*, jclass, jlong handle) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        auto inst = FindAudioPlayer(handle);
        if (!inst) return;
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (inst->engine) {
            inst->engine->Pause();
            inst->engine->SetCurrentTime(0.0);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_app_honmani_reader_desktop_NativeWin32Bridge_audioDestroy(JNIEnv*, jclass, jlong handle) {
    try {
        ComInitGuard com(COINIT_MULTITHREADED);
        std::shared_ptr<AudioInstance> inst;
        {
            std::lock_guard<std::mutex> lock(g_audioMutex);
            auto it = g_audioPlayers.find(handle);
            if (it == g_audioPlayers.end()) return;
            inst = std::move(it->second);
            g_audioPlayers.erase(it);
        }
        std::lock_guard<std::mutex> lock(inst->mutex);
        if (inst->notify) inst->notify->Close();
        if (inst->engine) {
            inst->engine->Pause();
            inst->engine->Shutdown();
            inst->engine.Reset();
        }
        inst->notify.Reset();
    } catch (...) {
    }
}

}  // extern "C"
