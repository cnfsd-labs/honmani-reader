/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.data.library

import android.net.Uri
import android.provider.DocumentsContract

/**
 * Where Android's folder picker starts when Honmani wants to read what is inside. By itself the picker
 * opens the "Downloads" shortcut, which hides files Android doesn't know, such as `.cbz`.
 */
val DEVICE_STORAGE_URI: Uri by lazy {
    DocumentsContract.buildRootUri("com.android.externalstorage.documents", "primary")
}
