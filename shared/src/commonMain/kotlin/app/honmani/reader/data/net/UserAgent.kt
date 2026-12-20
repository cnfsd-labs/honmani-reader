package app.honmani.reader.data.net

/**
 * The User-Agent of every HTTP request Honmani makes. Fixed per platform, so that no request
 * carries a device model, OS build or runtime version.
 */
expect val USER_AGENT: String
