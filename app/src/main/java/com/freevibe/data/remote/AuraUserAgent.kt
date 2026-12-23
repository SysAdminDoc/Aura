package com.freevibe.data.remote

import com.freevibe.BuildConfig

/**
 * What Aura calls itself on every request. Wikimedia refuses clients whose User-Agent doesn't say which app it is
 * and where to reach its author, so the version and the repository are both in it.
 */
val AURA_USER_AGENT: String = "Aura/${BuildConfig.VERSION_NAME} (https://github.com/SysAdminDoc/Aura; Android)"
