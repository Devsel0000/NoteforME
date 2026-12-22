package com.noteforme

import android.content.res.Resources
import androidx.annotation.StringRes

/** 문자열 리소스 도우미. Composable이 아닌 곳에서도 쓴다. 언어를 바꾸면 Activity가 다시 만들어져(onCreate) 최신 Resources로 교체된다 */
object S {
    @Volatile var res: Resources? = null
    fun get(@StringRes id: Int, vararg args: Any?): String {
        val r = res ?: return ""
        return if (args.isEmpty()) r.getString(id) else r.getString(id, *args)
    }
}
