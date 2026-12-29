package com.hyunnyApps.nonogram.ui.components

import androidx.compose.runtime.Composable
import java.util.Locale
import androidx.compose.ui.platform.LocalConfiguration
import com.hyunnyApps.nonogram.core.format.Localized

/**
 * 퍼즐·팩 이름을 앱(또는 기기) 언어로. 한국어·일본어·중국어 번체(대만·홍콩·Hant)는 그 이름, 그 밖은 영어.
 * 콘텐츠에 그 언어 이름이 없으면 영어 이름을 쓴다.
 */
@Composable
fun Localized.text(): String {
    val locales = LocalConfiguration.current.locales
    val locale = if (locales.isEmpty) null else locales[0]
    return when {
        locale == null -> en
        locale.language == "ko" -> ko
        locale.language == "ja" -> ja ?: en
        locale.language == "zh" && isTraditional(locale) -> zhHant ?: en
        else -> en
    }
}

/** 중국어 번체인지: 문자 체계가 Hant 이거나, 문자 체계 없이 대만·홍콩·마카오 지역 */
private fun isTraditional(locale: Locale): Boolean =
    locale.script == "Hant" || (locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO"))
