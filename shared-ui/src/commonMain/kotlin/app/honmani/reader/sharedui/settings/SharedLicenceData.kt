package app.honmani.reader.sharedui.settings

/**
 * Open-source licence notices bundled with Honmani (`shared/assets/licenses/`).
 */
enum class SharedLicence(
    val title: String,
    val assetFileName: String,
    val url: String,
    val fallbackSummary: String,
) {
    GPL_3_0(
        title = "GNU General Public License v3.0",
        assetFileName = "gpl-3.0.txt",
        url = "https://www.gnu.org/licenses/gpl-3.0.html",
        fallbackSummary = "GNU General Public License, version 3 or (at your option) any later version. " +
            "This program is free software and comes with ABSOLUTELY NO WARRANTY.",
    ),
    TTU(
        title = "ッツ Ebook Reader (BSD 3-Clause)",
        assetFileName = "ttu.txt",
        url = "https://github.com/ttu-ttu/ebook-reader/blob/main/LICENSE",
        fallbackSummary = "Redistribution and use in source and binary forms, with or without modification, " +
            "are permitted provided that the BSD 3-Clause conditions are met.",
    ),
    TTU_LIBRARIES(
        title = "Libraries in the reader",
        assetFileName = "ttu-libraries.txt",
        url = "https://github.com/ttu-ttu/ebook-reader",
        fallbackSummary = "Third-party libraries bundled inside ッツ Ebook Reader (Svelte, RxJS, zip.js, Font Awesome, and others).",
    ),
    APACHE_2_0(
        title = "Apache License 2.0",
        assetFileName = "apache-2.0.txt",
        url = "https://www.apache.org/licenses/LICENSE-2.0",
        fallbackSummary = "Licensed under the Apache License, Version 2.0. You may obtain a copy of the License at the URL below.",
    ),
    PROTOBUF(
        title = "Protocol Buffers (BSD 3-Clause)",
        assetFileName = "protobuf.txt",
        url = "https://github.com/protocolbuffers/protobuf/blob/main/LICENSE",
        fallbackSummary = "Redistribution and use in source and binary forms, with or without modification, " +
            "are permitted provided that the BSD 3-Clause conditions are met.",
    ),
    UNICODE(
        title = "Unicode License v3",
        assetFileName = "unicode.txt",
        url = "https://www.unicode.org/license.txt",
        fallbackSummary = "Unicode License v3 for Unihan database data (Unicode, Inc.).",
    ),
    CC_BY_4_0(
        title = "Creative Commons Attribution 4.0 (CC BY 4.0)",
        assetFileName = "cc-by-4.0.txt",
        url = "https://creativecommons.org/licenses/by/4.0/legalcode",
        fallbackSummary = "Creative Commons Attribution 4.0 International Public License. " +
            "Used by NDLOCR-Lite models (National Diet Library of Japan) and Aozora Bunko catalogue metadata.",
    ),
    MIT(
        title = "ONNX Runtime (MIT License)",
        assetFileName = "mit.txt",
        url = "https://opensource.org/licenses/MIT",
        fallbackSummary = "Permission is hereby granted, free of charge, to any person obtaining a copy of this software " +
            "and associated documentation files, without restriction, subject to the MIT License notice.",
    ),
    WEBVIEW2(
        title = "Microsoft WebView2 SDK License",
        assetFileName = "webview2.txt",
        url = "https://www.nuget.org/packages/Microsoft.Web.WebView2/license",
        fallbackSummary = "Microsoft WebView2 Runtime / SDK notice (BSD 3-Clause / Microsoft license terms).",
    ),
    ;
}

/** Loads bundled licence texts from classpath resources (`assets/licenses/<file>.txt`) with clean fallbacks. */
object SharedLicenceData {
    private val BLANK_LINE = Regex("\n[ \t]*\n")

    /** Reads the licence text from the classpath bundle, or falls back to the built-in summary + URL. */
    fun loadText(licence: SharedLicence): String {
        val candidates = listOf(
            "/assets/licenses/${licence.assetFileName}",
            "/licenses/${licence.assetFileName}",
        )
        for (path in candidates) {
            val stream = SharedLicenceData::class.java.getResourceAsStream(path)
                ?: Thread.currentThread().contextClassLoader?.getResourceAsStream(path.removePrefix("/"))
            if (stream != null) {
                val text = runCatching { stream.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
                if (!text.isNullOrBlank()) return text
            }
        }
        return "${licence.fallbackSummary}\n\nFull text: ${licence.url}"
    }

    /** Reflows hard-wrapped plain-text licence paragraphs for readable display. */
    fun paragraphs(text: String): List<String> =
        text.replace("\r\n", "\n")
            .split(BLANK_LINE)
            .map { paragraph -> paragraph.lines().joinToString(" ") { it.trim() }.trim() }
            .filter { it.isNotEmpty() }
}
