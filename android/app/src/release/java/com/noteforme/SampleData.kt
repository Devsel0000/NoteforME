package com.noteforme

import android.content.SharedPreferences

/** 릴리스 변형: 샘플 데이터 기능 없음(디버그 소스셋에만 실제 구현이 있다) */
object SampleData {
    const val available = false
    fun create(store: Store, prefs: SharedPreferences): Int = 0
}
