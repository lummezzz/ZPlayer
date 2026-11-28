package com.allplayer.ui.i18n

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.allplayer.data.SettingsStore

/** App 的语言。目前只有中文和英文两种，够用了。 */
enum class AppLanguage(val tag: String) {
    ZH("zh"),
    EN("en");

    companion object {
        /** 存进去的值认不出来（旧版本没有这个设置 / 脏数据）时一律当中文。 */
        fun of(tag: String?): AppLanguage = if (tag == EN.tag) EN else ZH
    }
}

/**
 * 极简的界面文案层：**以中文原文为 key**，英文走 [EnStrings] 的查表。
 *
 * 为什么不用 Android 的 `values-en/strings.xml`：
 * 1. 那套要改一整个 locale 配置、还要 `recreate()` Activity 才生效，切个语言黑一下屏；
 *    这里 `language` 是 Compose 状态，切完立刻重组，播放页都不用退出。
 * 2. 这个 App 的文案全写在 Compose 里（没有任何 XML 资源），按中文原文当 key
 *    意味着**没翻译的句子不会变空**，最差情况就是这一句还是中文。
 *
 * 代价是"漏翻"不会报错，所以 [EnStrings] 要当成一份清单来维护：
 * 新增界面文字时顺手去那边补一条英文。
 */
object I18n {

    /** 当前语言。Compose 里读它会自动订阅（见 [tr]）。 */
    var language: AppLanguage by mutableStateOf(AppLanguage.ZH)
        private set

    /** 启动时从设置里恢复一次（`MainActivity.onCreate` 调）。 */
    fun load(context: Context) {
        language = AppLanguage.of(SettingsStore(context).language)
    }

    /** 切换语言并落盘；调用后所有用 [tr] 的地方会立刻重组。 */
    fun switchTo(context: Context, lang: AppLanguage) {
        language = lang
        SettingsStore(context).language = lang.tag
    }

    /**
     * 非 Composable 场景用（点击回调里的 Toast、纯 Kotlin 工具函数）。
     *
     * Composable 里请用 [tr] —— 只有它会订阅语言变化。
     */
    fun t(zh: String): String =
        if (language == AppLanguage.EN) EnStrings[zh] ?: zh else zh
}

/**
 * 取当前语言的文案。参数写**中文原文**：
 * 中文模式原样返回，英文模式查 [EnStrings]，表里没有就回落中文。
 *
 * 带参数的句子不要在调用处拼字符串（英文语序可能不同），
 * 用 `%s` / `%d` 占位，再 `.format(...)`：
 * ```
 * tr("已看 %s / %s").format(played, total)
 * ```
 */
@Composable
fun tr(zh: String): String =
    if (I18n.language == AppLanguage.EN) EnStrings[zh] ?: zh else zh
