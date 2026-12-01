package com.metrolist.music.constants

import androidx.datastore.preferences.core.stringPreferencesKey

enum class PlayerStyle { DEFAULT, FULLART, SPOTIFY, MINIMAL }

val PlayerStyleKey = stringPreferencesKey("playerStyle")
