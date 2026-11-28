package com.allplayer.ui.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Rational
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.allplayer.R
import com.allplayer.data.Episode
import com.allplayer.data.EpisodeIndex
import com.allplayer.data.EpisodeMarks
import com.allplayer.data.EpisodeMarksStore
import com.allplayer.data.ExtraSubtitle
import com.allplayer.data.FrameCache
import com.allplayer.data.MediaStoreRepository
import com.allplayer.data.PlaybackState
import com.allplayer.data.PlaybackStateStore
import com.allplayer.data.ProgressStore
import com.allplayer.data.ResumePoint
import com.allplayer.data.SettingsStore
import com.allplayer.data.StorageAccess
import com.allplayer.data.SubtitleExtraStore
import com.allplayer.data.ThumbnailStore
import com.allplayer.data.VideoFrames
import com.allplayer.player.AppScope
import com.allplayer.player.MarksProbe
import com.allplayer.player.PipActionReceiver
import com.allplayer.player.PlaybackService
import com.allplayer.player.PlayerDiagnostics
import com.allplayer.player.PlayerHolder
import com.allplayer.subtitle.SubtitleCandidate
import com.allplayer.subtitle.SubtitleFinder
import com.allplayer.subtitle.SubtitleLine
import com.allplayer.subtitle.SubtitleLoader
import com.allplayer.subtitle.SubtitleTimeline
import com.allplayer.subtitle.toSubtitleLine
import com.allplayer.ui.PlayTarget
import com.allplayer.ui.ThinProgressBar
import com.allplayer.ui.formatDuration
import com.allplayer.ui.i18n.I18n
import com.allplayer.ui.i18n.tr
import com.allplayer.ui.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private val SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)

/** 双击快进/快退的步长。 */
private const val STEP_MS = 5_000L

/** 按住屏幕时的临时倍速。 */
private const val HOLD_BOOST_SPEED = 3.0f

/** 上次看到 ≥95% 的片子：照常续播，但中央给一个「从头播放」的出口。 */
private const val RESTART_PROMPT_FRACTION = 0.95f

/** 「从头播放」提示多久自动收掉。 */
private const val RESTART_PROMPT_TIMEOUT_MS = 3_000L

/**
 * 没识别到片尾时，「下一集」在播到这个比例时提前出现。
 *
 * 识别到片尾就按片尾起点来（见 [EpisodeMarks]），比 97% 准得多 ——
 * 正片一结束其实就没内容了，剩下几分钟全是滚字幕。
 */
private const val NEXT_EPISODE_FALLBACK_FRACTION = 0.97f

/**
 * 横屏时「跳过片头」/「下一集」距屏幕底部的距离。
 *
 * 控制层从下往上依次是：8dp 空白 → 进度条行（48dp 触摸高度 + 2dp 上下内边距 = 52dp）
 * → 一排 42dp 的功能按钮（下内边距 2dp）。
 * 所以功能按钮的**下边缘**在 8 + 52 + 2 = 62dp 处 —— 把动作按钮也放到 62dp，
 * 左边这两个胶囊和右边倍速/字幕那一排就落在同一条底线上。
 *
 * 横屏能用这条底线，是因为动作按钮落**左下角**、功能按钮靠右，横向不打架。
 */
private val ACTION_BOTTOM_PADDING = 62.dp

/**
 * 竖屏时距屏幕底部的距离。
 *
 * 竖屏没有"左下角"可用，动作按钮只能底部居中；而功能按钮那一排是**占满整行、靠右排**
 * （6 个 × 42dp ≈ 262dp），在 360dp 宽的屏幕上从 x≈88 一直排到右边缘，
 * 正好压住居中的胶囊。所以竖屏必须整个让开这一排 + 进度条，
 * 62 + 42（按钮行）+ 8（间距）+ 余量 ≈ 140dp 往上。
 *
 * 用户反馈"可以多移一些"，再留一点呼吸空间到 148dp —— 竖屏画面高，
 * 这个位置仍在屏幕下部，不挡主体画面。
 */
private val ACTION_BOTTOM_PADDING_PORTRAIT = 148.dp

/** 横屏时「跳过片头」/「下一集」距屏幕左边缘的距离（左下角）。 */
private val ACTION_SIDE_PADDING = 16.dp

/**
 * 屏幕尺寸分档。
 *
 * 按屏幕**短边**分，而不是按宽度：横屏时宽度是长边（手机横屏接近 900dp），
 * 拿它分档会把所有手机都算成"大屏"。短边才是真正决定"挤不挤"的那个尺寸。
 */
private enum class ScreenSize { Compact, Medium, Expanded }

/** 短边 dp → 分档。360dp 以下是老款小屏，600dp 以上是平板。 */
private fun screenSizeOf(shortEdgeDp: Int): ScreenSize = when {
    shortEdgeDp < 360 -> ScreenSize.Compact
    shortEdgeDp <= 600 -> ScreenSize.Medium
    else -> ScreenSize.Expanded
}

/** 动作按钮显示多久后自动变淡。 */
private const val ACTION_DIM_DELAY_MS = 8_000L

/** 锁屏后解锁按钮停留多久自动淡出（点屏幕可重新唤出）。 */
private const val UNLOCK_HINT_TIMEOUT_MS = 5_000L

/**
 * 播放器报错时，位置已经落在片尾这么多比例之后 —— 判定为"读到了文件真实的末尾"，
 * 而不是"文件坏了"。
 *
 * 常见于 WEB-DL 的 MKV：封装头里写的时长比实际数据长（下载不全 / 二次封装），
 * 双击快进跳到那段"不存在的尾巴"上，ExoPlayer 读不到 cluster 就抛
 * `ERROR_CODE_IO_UNSPECIFIED`。以前这里会弹提示 + 回退 3 秒重新 prepare，
 * 表现就是"片尾报错、画面卡住、还自己重播一遍"。现在按播放结束处理。
 */
private const val END_ERROR_FRACTION = 0.9f

/** 居中播放键：图标尺寸与命中范围分开，图标不放大但点击更好按。 */
private val PLAY_ICON_SIZE = 58.dp
private val PLAY_HIT_SIZE = 108.dp

/** 拖动进度条时小窗的尺寸（16:9）。竖屏放不下时按黑区高度等比缩。 */
private val PREVIEW_WIDTH = 168.dp
private val PREVIEW_HEIGHT = 94.dp

/** 横屏小窗底边离进度条顶端再高这么多：正好让开按钮行（42dp 按钮 + 间距）。 */
private val PREVIEW_CLEARANCE = 56.dp

/**
 * 起播后等多久开始预取画面（毫秒）。
 *
 * 刚 `prepare` 的那几秒 ExoPlayer 正在建解码器、填缓冲，这时候再开一路
 * `MediaMetadataRetriever` 去解帧，弱机上会直接拖慢起播。等 2 秒基本就稳了。
 */
private const val PREFETCH_DELAY_MS = 2_000L

/**
 * 拖动时查预取缓存的防抖（毫秒）。
 *
 * 手指每移动一像素 Slider 都会回调，不加防抖就是每秒几十次文件判断。
 * 30ms 只够滤掉"连续移动中"的中间态，手感上仍是即时的。
 */
private const val PREVIEW_CACHE_DEBOUNCE_MS = 30L

/**
 * 手势层四周额外让出的余量。
 *
 * 系统手势热区（[WindowInsets.systemGestures]）本身各家 ROM 上报得偏保守，
 * 只贴着它让开几像素、手指稍微靠外一点仍然会被识别成"从边缘划出来"。
 * 所以在系统热区之外再各让一圈：左右 10dp（返回手势）、底部 10dp（上滑回桌面）、
 * 顶部 12dp（下拉通知栏 / 控制中心）。
 */
private val GESTURE_SAFE_SIDE = 10.dp
private val GESTURE_SAFE_TOP = 12.dp
private val GESTURE_SAFE_BOTTOM = 10.dp

@Composable
fun PlayerScreen(target: PlayTarget, onBack: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val window = activity.window
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val settings = remember { SettingsStore(context) }
    val progressStore = remember { ProgressStore(context) }
    // 每部片子各自的播放状态（字幕 / 音轨 / 画面大小 / 倍速 / 字幕样式…）
    val stateStore = remember { PlaybackStateStore(context) }
    // 自行加载的字幕列表（主 / 副各一组，跟着视频走）
    val extraStore = remember { SubtitleExtraStore(context) }
    // 自动识别出的片头 / 片尾（每部片子一份，识别一次就缓存）
    val marksStore = remember { EpisodeMarksStore(context) }
    // 退出播放时给「继续观看」截的那一帧（磁盘上的小 JPEG）
    val thumbnailStore = remember { ThumbnailStore(context) }
    val player = remember { PlayerHolder.get(context) }
    val scope = rememberCoroutineScope()
    val repo = remember { MediaStoreRepository(context) }

    // 选集换片不离开本页面：把"当前在播的"存成内部状态，切集只改这个值，
    // 播放器的 setMediaItem 由下面的 LaunchedEffect(current.uri) 负责
    var current by remember { mutableStateOf(target) }
    // onDispose / ON_STOP 里要存进度，必须拿到最新的 target，不能是首次组合捕获的那个
    val latestTarget = rememberUpdatedState(current)

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    /*
     * 字幕字号基准：**屏幕真实短边**，与方向无关。
     *
     * 不能用 Compose 的窗口短边 —— 横屏时它取的是"高度"、竖屏时取的是"宽度"，
     * 而系统栏 / 刘海 / 挖孔在这两处吃掉的像素并不一样，同一个倍率会算出两个字号
     * （横屏 100% 看着刚好，竖屏同样 100% 明显偏大）。
     * 真实短边在两种方向下是同一个数，横竖屏才算严格等大。
     */
    val subtitleBasePx = remember(context) {
        // 用**窗口真实边界**而不是 resources.displayMetrics：后者在横竖屏下
        // 会被系统栏 / 刘海扣掉不同的量，短边就不再是同一个数了
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.currentWindowMetrics.bounds
        } else {
            @Suppress("DEPRECATION")
            val p = Point().also { wm.defaultDisplay.getRealSize(it) }
            Rect(0, 0, p.x, p.y)
        }
        minOf(bounds.width(), bounds.height()).toFloat()
    }

    /*
     * 响应式：动作按钮（跳过片头 / 下一集）的位置按屏幕尺寸分档。
     *
     * 以前是写死的 62dp（横）/ 148dp（竖），在 320dp 的小屏上竖屏留白太多，
     * 按钮离画面主体太远；在平板上又太贴边。分档之后：
     * - 小屏（短边 < 360dp）：竖屏 132dp、横屏 54dp、左右 12dp
     * - 普通手机（360–600dp）：保持原来的 148dp / 62dp / 16dp
     * - 平板（> 600dp）：竖屏 176dp、横屏 72dp、左右 24dp
     */
    val screenSize = screenSizeOf(
        minOf(configuration.screenWidthDp, configuration.screenHeightDp)
    )
    val actionBottomPadding = when {
        isPortrait && screenSize == ScreenSize.Compact -> 132.dp
        isPortrait && screenSize == ScreenSize.Expanded -> 176.dp
        isPortrait -> ACTION_BOTTOM_PADDING_PORTRAIT
        screenSize == ScreenSize.Compact -> 54.dp
        screenSize == ScreenSize.Expanded -> 72.dp
        else -> ACTION_BOTTOM_PADDING
    }
    val actionSidePadding = when (screenSize) {
        ScreenSize.Compact -> 12.dp
        ScreenSize.Medium -> ACTION_SIDE_PADDING
        ScreenSize.Expanded -> 24.dp
    }

    // 卡片弹出方向：横屏全部从右侧滑出；竖屏倍速/字幕/选集从底部弹出（约 1/3 屏高）。
    // 提到这里是因为字幕的最低位置要按"卡片有没有挡住底部"来算。
    val sheetPlacement = if (isPortrait) PanelPlacement.Bottom else PanelPlacement.End
    val sheetHeight = if (isPortrait) 0.34f else 1f

    var isPlaying by remember { mutableStateOf(false) }
    /**
     * 中央按钮该画"暂停"还是"播放"。
     *
     * 不能直接用 [isPlaying]：ExoPlayer 在 seek / 重新缓冲时会先回调
     * `onIsPlayingChanged(false)`，哪怕用户根本没暂停 —— 双击快进那一下，
     * 中央的暂停图标会闪成三角形再闪回来。这里跟的是"用户意图"（playWhenReady）
     */
    var playIntent by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    /**
     * 刚 seek 到、但播放器还没真正落到那个位置的目标点。
     *
     * seekTo 之后 `currentPosition` 还有一小段时间是旧值（远距离 seek 更久），
     * 进度条若照旧值刷新，松手那一瞬间白竖线会往回跳一下再弹回来。
     * 有值时进度条先钉在这里，等播放器追上来再交权。
     */
    var seekHoldMs by remember { mutableStateOf<Long?>(null) }
    var seekHoldDeadline by remember { mutableLongStateOf(0L) }
    // 字幕状态用 State 对象而不是普通值：拖动滑块时只让字幕层和滑块重组，
    // 不要把视频 / 手势层 / 控制层一起重组，否则实时预览会掉帧。
    // 主 / 副两套是为了双语字幕：副字幕单独一条时间轴，渲染时叠在主字幕上方。
    val subLines = remember { mutableStateOf<List<SubtitleLine>>(emptyList()) }
    val subLinesSecondary = remember { mutableStateOf<List<SubtitleLine>>(emptyList()) }
    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    /** 锁屏后中央两侧的解锁按钮是否还显示着：出现 5 秒后淡出，点屏幕可重新唤出。 */
    var unlockVisible by remember { mutableStateOf(false) }
    /** 每次点屏幕 +1，用来把 5 秒倒计时重置（见下面那个 LaunchedEffect）。 */
    var unlockTick by remember { mutableIntStateOf(0) }
    var inPip by remember { mutableStateOf(activity.isInPictureInPictureMode) }
    var speed by remember { mutableFloatStateOf(settings.speed) }
    val subtitleScale = remember { mutableFloatStateOf(settings.subtitleScale) }
    // 横竖屏分开记：竖屏可视高度是横屏的两倍多，同一比例看起来完全是两个位置
    val subtitleBottomPortrait = remember { mutableFloatStateOf(settings.subtitleBottomPortrait) }
    val subtitleBottomLandscape = remember { mutableFloatStateOf(settings.subtitleBottomLandscape) }
    var subtitleOffset by remember { mutableFloatStateOf(settings.subtitleOffset) }
    // 字幕外观：颜色 / 描边 / 底衬，每部片各记一份，首次看回落全局默认
    var subtitleColor by remember { mutableIntStateOf(settings.subtitleColor) }
    var subtitleOutline by remember { mutableFloatStateOf(settings.subtitleOutline) }
    var subtitleBackground by remember { mutableFloatStateOf(settings.subtitleBackground) }
    var draggingSubtitle by remember { mutableStateOf<SubtitleField?>(null) }
    /*
     * 画面放大（与倍速同排的倒数第二个按钮）。
     *
     * **完全由方向决定，且不记进每部片子的状态**：
     * - 横屏默认开：横屏时画面铺满整块屏幕才是正常的观影状态，两侧不留黑边；
     * - 竖屏默认关：竖屏放大会把 16:9 的画面左右各裁掉一大截，字幕都可能被切；
     * - 横转竖自动关、竖转横自动开 —— 靠 `remember(isPortrait)` 实现：
     *   方向一变，覆盖值立刻作废，新方向**第一帧**就是默认值，不需要事后纠正。
     *
     * 用户在当前方向里点一下改的是 [fillOverride]，只对这一次有效；
     * 旋转之后仍然回到"该方向该有的样子"。
     */
    var fillOverride by remember(isPortrait) { mutableStateOf<Boolean?>(null) }
    val fillScreen = fillOverride ?: !isPortrait
    /** 自动识别出的片头 / 片尾；进度条上的点、「跳过片头」、「下一集」的时机都靠它。 */
    var marks by remember { mutableStateOf(EpisodeMarks()) }
    /** 是否允许后台播放：关掉后一离开播放页（或锁屏）就暂停并收掉通知。 */
    var backgroundPlay by remember { mutableStateOf(settings.backgroundPlay) }
    var seekPreview by remember { mutableStateOf<Long?>(null) }
    /*
     * 拖动进度条时的小窗预览。
     *
     * 位置全在"整页坐标系（px）"里算：进度条自己 onGloballyPositioned 报到 [sliderLeft] /
     * [sliderTop] / [sliderWidth]，整页尺寸由根 Box 报到 [pageSize]，
     * 视频宽高比从播放器拿（竖屏要靠它算"画面下方还有多少黑区"）。
     */
    var sliderLeft by remember { mutableFloatStateOf(0f) }
    var sliderTop by remember { mutableFloatStateOf(0f) }
    var sliderWidth by remember { mutableFloatStateOf(0f) }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    var videoAspect by remember { mutableFloatStateOf(0f) }
    var previewFrame by remember { mutableStateOf<Bitmap?>(null) }
    // 右侧时长文本：点一下切成"剩余时长"，再点回总时长
    var showRemaining by remember { mutableStateOf(false) }

    // ---------- 片尾 / 重播 / 按住倍速 ----------
    /** 这一遍已经放完（自然结束，或片尾越界报错），不再自动重播、也不会自动跳下一集。 */
    var finished by remember { mutableStateOf(false) }
    /** 放完后可以接着播的那一集；null 表示没有（那就直接退回主页）。 */
    var nextEpisode by remember { mutableStateOf<Episode?>(null) }
    /** 中央的「从头播放」提示（从 ≥95% 的进度续播进来时给一次选择）。 */
    var restartPrompt by remember { mutableStateOf(false) }
    /** 长按 3 倍速是否正在生效。 */
    var holdBoost by remember { mutableStateOf(false) }
    /**
     * 本片实测能安全 seek 到的最后位置（0 = 还不知道，按 duration 算）。
     *
     * 有些文件的头部时长比真实数据长，只要在片尾报过一次越界错，
     * 就把当时的播放位置记下来 —— 之后的快进都夹在它之前，不再反复踩雷。
     */
    var playableEndMs by remember { mutableLongStateOf(0L) }
    /** 这次是从片尾（≥95%）续播进来的：那一瞬间的"触底"不算看完，停在片尾等用户选。 */
    var resumedNearEnd by remember { mutableStateOf(false) }
    /** 从片尾续播时的起始位置 —— 用来判断"触底"是不是刚开场就发生的。 */
    var resumeStartMs by remember { mutableLongStateOf(0L) }
    var brightness by remember { mutableFloatStateOf(0.5f) }
    var volume by remember { mutableFloatStateOf(0.5f) }
    var indicator by remember { mutableStateOf<Indicator?>(null) }
    var indicatorTick by remember { mutableIntStateOf(0) }
    var tracksVersion by remember { mutableIntStateOf(0) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showEpisodeSheet by remember { mutableStateOf(false) }
    var episodes by remember { mutableStateOf<List<Episode>>(emptyList()) }
    var episodesLoading by remember { mutableStateOf(false) }
    var showAudioSheet by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var orientationLocked by remember { mutableStateOf(false) }
    var localSubtitles by remember { mutableStateOf<List<SubtitleCandidate>>(emptyList()) }
    /** 这部片被"删除"（隐藏）掉的同目录字幕路径，面板底部据此显示恢复入口。 */
    // 当前挂的是哪种字幕：关闭 / 内嵌轨道 / 外挂文件（每部片子各记一份）
    var subtitleMode by remember { mutableIntStateOf(PlaybackState.MODE_NONE) }
    // 外挂字幕的文件名与绝对路径；内嵌轨道的 label
    var activeSubtitle by remember { mutableStateOf<String?>(null) }
    var externalPath by remember { mutableStateOf<String?>(null) }
    var embeddedLabel by remember { mutableStateOf<String?>(null) }
    // 副字幕（双语）：必须声明在 saveState() 之前，它是局部函数，只能用先声明的变量
    var secondTimeline by remember { mutableStateOf<SubtitleTimeline?>(null) }
    var secondLabel by remember { mutableStateOf<String?>(null) }
    var secondPath by remember { mutableStateOf<String?>(null) }
    /** 上次用过的副字幕路径：关掉副字幕后再点「打开副字幕」要能还原，但落盘时按"已关闭"存。 */
    var lastSecondPath by remember { mutableStateOf<String?>(null) }
    // 用户自己「从文件加载」的字幕（主 / 副各一份，跟着视频走）
    var customSubtitles by remember { mutableStateOf<List<ExtraSubtitle>>(emptyList()) }
    var customSecondary by remember { mutableStateOf<List<ExtraSubtitle>>(emptyList()) }
    // 当前音轨 label（序号在保存时从 audioTracks 现算，label 只是给"下次认回来"用的）
    var audioLabel by remember { mutableStateOf<String?>(null) }
    var hasFileAccess by remember { mutableStateOf(StorageAccess.hasAllFiles(context)) }
    // 待还原的内嵌字幕 / 音轨：要等 Tracks 加载完才能选中，先挂在这里
    val pendingTracks = remember { PendingTracks() }

    val textTracks = remember(tracksVersion) { collectTracks(player, C.TRACK_TYPE_TEXT) }
    val audioTracks = remember(tracksVersion) { collectTracks(player, C.TRACK_TYPE_AUDIO) }

    /**
     * 把当前这部片子的播放状态落盘。
     *
     * 每次改动立刻写，而不是等退出：Android 杀后台不会给 onDispose / ON_STOP
     * 第二次机会，只有"改完就存"才保证不丢。这些都是人手点的操作，
     * 一次 SQLite 写入的开销可以完全忽略。
     */
    fun saveState() {
        val key = current.uri.toString()
        val state = PlaybackState(
            subtitleMode = subtitleMode,
            subtitleLabel = when (subtitleMode) {
                PlaybackState.MODE_EXTERNAL -> activeSubtitle
                PlaybackState.MODE_EMBEDDED -> embeddedLabel
                else -> null
            },
            subtitlePath = if (subtitleMode == PlaybackState.MODE_EXTERNAL) externalPath else null,
            subtitleTrack = textTracks.indexOfFirst { it.selected }.coerceAtLeast(0),
            subtitleScale = subtitleScale.floatValue,
            subtitleBottom = subtitleBottomLandscape.floatValue,
            subtitleBottomPortrait = subtitleBottomPortrait.floatValue,
            subtitleBottomLandscape = subtitleBottomLandscape.floatValue,
            subtitleOffset = subtitleOffset,
            subtitleColor = subtitleColor,
            subtitleOutline = subtitleOutline,
            subtitleBackground = subtitleBackground,
            subtitleSecondaryLabel = secondLabel,
            subtitleSecondaryPath = secondPath,
            audioLabel = audioLabel ?: audioTracks.firstOrNull { it.selected }?.label,
            audioIndex = audioTracks.indexOfFirst { it.selected }.coerceAtLeast(0),
            speed = speed,
        )
        AppScope.io.launch { runCatching { stateStore.save(key, state) } }
    }

    /**
     * 给「继续观看」留一张"退出时那一帧"的缩略图。
     *
     * 门槛与进度记录一致（≥5 秒）：点开看一眼就退的片子本来也进不了那块列表，
     * 截了图也没人看，白占磁盘。取帧 / 压图都在 IO 线程上跑，不挡退出。
     */
    fun captureThumbnail(target: PlayTarget, positionMs: Long) {
        if (positionMs < 5_000L) return
        AppScope.io.launch {
            runCatching { thumbnailStore.save(target.uri, positionMs) }
        }
    }

    /**
     * 离开播放页：存进度 → 存缩略图 → 暂停 → 收掉媒体通知 → 回主页。
     *
     * 和"切到后台"是两件事：按 Home / 切别的 App 只是让界面不可见，
     * 播放要继续（这是后台播放的意义）；只有主动退出播放页才真的停。
     */
    fun leavePlayer() {
        val pos = runCatching { player.currentPosition }.getOrDefault(0L)
        persistProgress(AppScope.io, progressStore, player, current)
        captureThumbnail(current, pos)
        runCatching { player.pause() }
        PlaybackService.stop(context)
        onBack()
    }

    // ---------- 片尾保护：seek 目标永远不会落到"片子不存在的位置" ----------

    /**
     * 这片子可靠的片尾位置。
     *
     * 正常情况就是 duration；一旦在片尾报过越界错，就用实测到的位置兜底 ——
     * 头部时长偏大的文件（下载不全、二次封装）靠这一步才不会每次都踩同一个坑。
     */
    fun effectiveEnd(): Long = when {
        playableEndMs > 0L && duration > 0L -> minOf(playableEndMs, duration)
        playableEndMs > 0L -> playableEndMs
        else -> duration
    }

    /** 把 seek 目标夹进"片子真实存在的区间"，且永远不落在正好等于 duration 的端点上。 */
    fun clampSeek(targetMs: Long): Long {
        val end = effectiveEnd()
        if (end <= 0L) return targetMs.coerceAtLeast(0L)
        val limit = (end - SEEK_END_GUARD_MS).coerceAtLeast(0L)
        return targetMs.coerceIn(0L, limit)
    }

    /** 目标位置是否已经在片尾（再快进也没有内容可放了）。 */
    fun isAtEnd(targetMs: Long): Boolean {
        val end = effectiveEnd()
        return end > 0L && targetMs >= end - 2 * SEEK_END_GUARD_MS
    }

    /**
     * 一遍放完了。
     *
     * 不做任何"自动"的事：不循环、不跳下一集、不弹错误。
     * 有下一集 → 中央给一个「下一集」按钮等用户点；没有 → 直接退回主界面。
     */
    fun handlePlaybackEnd() {
        if (finished) return
        // 从片尾续播进来的：播放器几乎立刻就触底，这不是"看完一遍"，
        // 只是停在片尾。留在画面上，让用户自己选「从头播放」还是返回。
        //
        // 判据是"从续播点起来几乎没往前走"，不是"这次是不是续播" ——
        // 96% 续播、真的又看了两分钟到结尾的，该正常走片尾流程（下一集 / 退回主页）。
        if (resumedNearEnd && player.currentPosition - resumeStartMs < 3_000L) return
        finished = true
        seekPreview = null
        controlsVisible = true
        runCatching { player.pause() }

        val index = episodes.indexOfFirst { it.item.uri == current.uri }
        val next = if (index >= 0) episodes.getOrNull(index + 1) else null
        if (next != null) {
            nextEpisode = next
        } else {
            // 最后一集放完：存进度、停服务、回主页（leavePlayer 里都做了）
            leavePlayer()
        }
    }

    /** 从头播放：清掉片尾状态，回到 0 秒继续。 */
    fun restartFromStart() {
        finished = false
        nextEpisode = null
        restartPrompt = false
        resumedNearEnd = false
        playableEndMs = 0L
        showRemaining = false
        controlsVisible = true
        player.seekTo(0L)
        // 同上：别让进度条在下一轮轮询之前还停在片尾
        position = 0L
        seekHoldMs = 0L
        seekHoldDeadline = SystemClock.elapsedRealtime() + SEEK_HOLD_TIMEOUT_MS
        // 片尾报错会把播放器留在 ERROR 态，光 seek 拉不回来
        if (player.playerError != null) player.prepare()
        player.play()
        isPlaying = true
        playIntent = true
    }

    /**
     * 已经从片尾状态里拖回去了：退出"已播完"，控制层恢复正常行为。
     *
     * 不写这一步的话，片尾把进度拖回中间后，中央仍然是「下一集」、
     * 播放键也点不动（playbackState 已经不是 ENDED 了，但 finished 还挂着）。
     */
    fun exitEndState() {
        if (!finished) return
        finished = false
        nextEpisode = null
    }

    /**
     * 所有 seek 的唯一入口：退出片尾态 → 夹住片尾 → 必要时从 ERROR 态拉回来。
     *
     * 最后那一步很关键：片尾越界报错后播放器停在 ERROR，只 seekTo 不会恢复解码，
     * 表现就是"拖回去还是黑屏"。必须补一次 prepare。
     */
    fun seekToSafely(targetMs: Long) {
        exitEndState()
        val target = clampSeek(targetMs)
        player.seekTo(target)
        // 进度条立刻落到目标点并"钉住"：seekTo 之后 player.currentPosition
        // 还会返回旧值几百毫秒，照它刷新就会看到竖线往回跳一下
        position = target
        seekHoldMs = target
        seekHoldDeadline = SystemClock.elapsedRealtime() + SEEK_HOLD_TIMEOUT_MS
        if (player.playerError != null) player.prepare()
    }
    // 外挂字幕的自解析时间轴：只有它存在时"字幕时间调整"才生效（内嵌轨道走 onCues，拿不到时间区间）
    var timeline by remember { mutableStateOf<SubtitleTimeline?>(null) }
    val latestTimeline = rememberUpdatedState(timeline)

    /** 副字幕：同样走自解析时间轴（副字幕只能挂外挂文件，内嵌轨道同时只能选一条）。 */
    suspend fun loadSecondTimeline(file: File?, label: String?, path: String?) {
        secondTimeline = if (file == null) null else withContext(Dispatchers.IO) {
            SubtitleTimeline.parse(file)
        }
        secondLabel = if (secondTimeline != null) label else null
        secondPath = if (secondTimeline != null) path else null
        if (secondTimeline == null) subLinesSecondary.value = emptyList()
    }

    /**
     * 按记录还原内嵌字幕 / 音轨。
     *
     * 只能挂在 onTracksChanged 上：override 需要真实的 TrackGroup 实例，
     * 而组合期的 textTracks / audioTracks 在换片那一瞬间还是上一集的。
     *
     * 关键细节：`setMediaItem` 会先回调一次**空轨道**，那时什么也匹配不上。
     * 所以"取到空列表"不能算消费，要留着等真正加载完的那一次；
     * 字幕和音轨各自独立消费，缺一条不会拖累另一条。
     */
    fun applyRememberedTracks(tracks: Tracks) {
        pendingTracks.text?.let { (label, index) ->
            val opts = collectTracks(tracks, C.TRACK_TYPE_TEXT)
            if (opts.isEmpty()) return@let
            pendingTracks.text = null
            val pos = matchTrack(opts, label, index)
            if (pos >= 0) {
                val opt = opts[pos]
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(TrackSelectionOverride(opt.group.mediaTrackGroup, opt.index))
                    .build()
                embeddedLabel = opt.label
                subtitleMode = PlaybackState.MODE_EMBEDDED
            } else if (opts.any { it.selected }) {
                // 记录对不上（重新封装换了轨道名），但播放器默认选中了某条 ——
                // 按实际状态走，否则面板会显示"关闭字幕"却在放内嵌字幕
                embeddedLabel = opts.firstOrNull { it.selected }?.label
                subtitleMode = PlaybackState.MODE_EMBEDDED
            }
        }
        pendingTracks.audio?.let { (label, index) ->
            val opts = collectTracks(tracks, C.TRACK_TYPE_AUDIO)
            if (opts.isEmpty()) return@let
            pendingTracks.audio = null
            val pos = matchTrack(opts, label, index)
            if (pos >= 0) {
                val opt = opts[pos]
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .setOverrideForType(TrackSelectionOverride(opt.group.mediaTrackGroup, opt.index))
                    .build()
                audioLabel = opt.label
            }
        }
        // 关闭字幕不依赖轨道内容，禁用类型本身就能生效
        if (pendingTracks.textOff) {
            pendingTracks.textOff = false
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
            subtitleMode = PlaybackState.MODE_NONE
            embeddedLabel = null
        }

        /*
         * 没有外挂字幕时，从文件自带的字幕轨里挑一条挂上（优先中文，其次第一条）。
         *
         * 以前是"没有中文就整类禁用"，于是文件明明带英文字幕、界面却显示"关闭"，
         * 用户会以为字幕坏了。现在只要文件里有文本轨就一定挂一条。
         */
        if (pendingTracks.autoEmbedded) {
            val opts = collectTracks(tracks, C.TRACK_TYPE_TEXT)
            if (opts.isNotEmpty()) {
                pendingTracks.autoEmbedded = false
                val chosen = opts.firstOrNull { isChineseTrackLabel(it.label) } ?: opts.first()
                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .setOverrideForType(
                        TrackSelectionOverride(chosen.group.mediaTrackGroup, chosen.index)
                    )
                    .build()
                embeddedLabel = chosen.label
                subtitleMode = PlaybackState.MODE_EMBEDDED
            }
        }
    }

    // ---------- 打开媒体：先还原这部片上次的状态，再决定挂哪个字幕 ----------
    // key 用 current.uri：选集换片时这段会重跑，等于"换片即还原 + prepare + 播放"
    LaunchedEffect(current.uri) {
        val playing = current
        val uriKey = playing.uri.toString()

        /*
         * 播放器里已经是这部片了（典型场景：后台播着，用户从通知点进来）。
         *
         * 这时候绝不能重跑 setMediaItem：那会把播放位置拉回进度记录、
         * 清掉缓冲、还可能短暂断一下声音。只把界面状态同步上去就行。
         * 判据同时看 uri 和"没在 IDLE"，避免刚 release 过又被误判。
         */
        val alreadyOpen = player.currentMediaItem?.localConfiguration?.uri?.toString() == uriKey &&
            player.playbackState != Player.STATE_IDLE

        val resume = runCatching { progressStore.resumeOf(uriKey) }
            .getOrDefault(ResumePoint(0L, 0L))
        // 从 ≥95% 续播：位置照记不误（用户可能就想看那最后几分钟），
        // 但中央额外给一个「从头播放」，3 秒内不点就淡出。
        val nearEnd = resume.fraction >= RESTART_PROMPT_FRACTION
        val startAt = if (resume.durationMs > 0L) {
            resume.positionMs.coerceIn(
                0L,
                (resume.durationMs - SEEK_END_GUARD_MS).coerceAtLeast(0L),
            )
        } else {
            resume.positionMs.coerceAtLeast(0L)
        }

        // 换片：片尾 / 重播 / 实测片尾全部回到初始态
        // （复用已在播的那份时，什么都没有"重新开始"，片尾态一律清零）
        finished = false
        nextEpisode = null
        restartPrompt = !alreadyOpen && nearEnd
        resumedNearEnd = !alreadyOpen && nearEnd
        resumeStartMs = if (alreadyOpen) player.currentPosition else startAt
        playableEndMs = 0L
        holdBoost = false

        // 换片后旧的轨道 / 字幕状态全部作废，否则面板里会显示上一集的选中项
        subtitleMode = PlaybackState.MODE_NONE
        activeSubtitle = null
        externalPath = null
        embeddedLabel = null
        pendingTracks.text = null
        pendingTracks.audio = null
        // 上一集的待办不能串到这一集：尤其 autoEmbedded，留着会把新片刚挂上的外挂顶掉
        pendingTracks.textOff = false
        pendingTracks.autoEmbedded = false
        episodesLoading = true

        // 轨道选择参数是 player 级的：上一部片子可能把字幕轨整个禁用了（"关闭字幕"），
        // 也可能把音轨 override 到了别的 group。换片必须清干净，
        // 否则新片会莫名沿用上一部的字幕/音轨设置（尤其"关闭字幕"会传染整部剧）
        //
        // 复用已在播的那份时不能清：清掉就等于把用户选好的字幕/音轨重置成默认
        if (!alreadyOpen) {
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                .build()
        }

        // 换片：画面放大回到「当前方向的默认值」（横屏开、竖屏关）。
        // 上一集手动点出来的覆盖值不能带到下一集
        fillOverride = null

        // 每部片子一份状态；第一次看这部片才回落到全局默认值
        val saved = runCatching { stateStore.load(uriKey) }.getOrNull()
        speed = saved?.speed ?: settings.speed
        // 旧版本字号上限是 2.4x，超出新滑杆范围时钳到 1.6x，否则面板会显示 200%+
        subtitleScale.floatValue =
            (saved?.subtitleScale ?: settings.subtitleScale).coerceIn(0.4f, 1.6f)
        subtitleBottomPortrait.floatValue =
            saved?.subtitleBottomPortrait ?: settings.subtitleBottomPortrait
        subtitleBottomLandscape.floatValue =
            saved?.subtitleBottomLandscape ?: settings.subtitleBottomLandscape
        subtitleOffset = saved?.subtitleOffset ?: settings.subtitleOffset
        // 字幕外观：老记录没有这三项，会自动落到全局默认值（默认就是白字 + 标准描边）
        subtitleColor = saved?.subtitleColor ?: settings.subtitleColor
        subtitleOutline = saved?.subtitleOutline ?: settings.subtitleOutline
        subtitleBackground = saved?.subtitleBackground ?: settings.subtitleBackground
        player.setPlaybackSpeed(speed)

        val visible = SubtitleFinder.find(context, playing.uri, playing.title)
        localSubtitles = visible

        // 自行加载过的字幕：读出来放进面板列表（主 / 副各一组）。
        // 顺手验一下文件还在不在 —— filesDir 里的副本被清理工具删掉时不该留下一行"点了没反应"。
        customSubtitles = extraStore.list(uriKey, ExtraSubtitle.ROLE_PRIMARY)
            .filter { SubtitleLoader.existingPersistent(context, it.path) != null }
        customSecondary = extraStore.list(uriKey, ExtraSubtitle.ROLE_SECONDARY)
            .filter { SubtitleLoader.existingPersistent(context, it.path) != null }

        /*
         * 挑字幕：**每次主动打开都自动开字幕**，不沿用"上次关着"的记录。
         *
         * 顺序：同目录最匹配的外挂字幕 → 文件自带字幕 → 都没有就不挂。
         * 候选列表已经按相似度排好（同名 / 同季同集优先，其次偏好中文），
         * 第一条就是最匹配的那份。
         *
         * 为什么不按记录还原「上次关着」：关过一次之后，之后每部片进来都是关的，
         * 对追剧的人来说和"字幕坏了"没区别。真想关的人，在面板里关一次即可，
         * 这一集里会一直保持关闭；下次重新打开再按自动规则来。
         *
         * 例外是「从通知回到正在播的那一部」（autoPlay = false）：
         * 字幕本来就挂在画面上，按记录认回来就行，重新挑一遍只会让画面闪一下。
         */
        val picked = when {
            !playing.autoPlay -> when {
                saved == null -> null
                saved.usesExternalSubtitle ->
                    resolveSubtitle(visible, saved.subtitleLabel, saved.subtitlePath)
                else -> null
            }
            else -> visible.firstOrNull()
        }

        /*
         * 挂外挂字幕：优先自己解析成时间轴（自绘，零卡顿）。
         * 解析不出来时退回"把字幕塞进 MediaItem"的老办法 —— 那是 TTML/DFXP 这类
         * 只有 ExoPlayer 认得、我们没有解析器的格式，不然它们就彻底用不了了。
         */
        var item = MediaItem.fromUri(playing.uri)
        var parsedTimeline: SubtitleTimeline? = null
        if (picked != null) {
            val cached = SubtitleLoader.cacheFromFile(context, picked.file)
            if (cached != null) {
                val utf8 = cached.path?.let { File(it) }
                parsedTimeline = utf8?.let {
                    withContext(Dispatchers.IO) { SubtitleTimeline.parse(it) }
                }
                activeSubtitle = picked.label
                externalPath = picked.file.absolutePath
                subtitleMode = PlaybackState.MODE_EXTERNAL
                if (parsedTimeline == null) {
                    item = mediaItemWithSubtitle(
                        playing.uri,
                        playing.title,
                        cached,
                        SubtitleLoader.mimeTypeOf(picked.file.name),
                        picked.label,
                    )
                }
            }
        }
        timeline = parsedTimeline
        if (parsedTimeline == null) subLines.value = emptyList()

        /*
         * 副字幕（双语）：**主动打开时一律关着**。
         *
         * 它是叠在主字幕上面的一条，忘了关会直接盖住主字幕；而且副字幕只支持外挂文件，
         * 上次那条未必还在。要双语的人从面板里点「打开副字幕」即可 ——
         * 面板仍然记得上次用过的路径，可以一键还原。
         * 只有"回到正在播的那一部"（从通知进来）才按记录恢复。
         */
        val savedSecondPath = saved?.subtitleSecondaryPath
        val savedSecond = if (!playing.autoPlay || savedSecondPath.isNullOrBlank()) null else {
            val f = File(savedSecondPath)
            f.takeIf { it.isFile }
        }
        if (savedSecond != null) {
            val secondaryCache = SubtitleLoader.cacheFromFile(context, savedSecond)
            loadSecondTimeline(
                secondaryCache?.path?.let { File(it) },
                saved?.subtitleSecondaryLabel ?: savedSecond.name,
                savedSecond.absolutePath,
            )
            // 记住"上次用的是哪条"：关掉副字幕后点「打开副字幕」直接还原它
            lastSecondPath = savedSecond.absolutePath
        } else {
            loadSecondTimeline(null, null, null)
            lastSecondPath = null
        }

        // 内嵌字幕 / 音轨得等 Tracks 加载完才能选中，先挂待办，onTracksChanged 里消费
        if (playing.autoPlay) {
            /*
             * 每次主动打开都自动开字幕：同目录没有外挂（或外挂读不出来）时，
             * 等轨道加载完挑一条**文件自带**的 —— 优先中文，没有中文就第一条。
             *
             * 以前是"没有中文就整类禁用"，结果文件明明有英文字幕、界面却显示"关闭"。
             * 宁可挂英文字幕，也不要让用户以为字幕坏了。
             */
            if (subtitleMode == PlaybackState.MODE_NONE) pendingTracks.autoEmbedded = true
            if (saved != null) pendingTracks.audio = saved.audioLabel to saved.audioIndex
        } else if (saved != null) {
            when {
                saved.usesEmbeddedSubtitle ->
                    pendingTracks.text = saved.subtitleLabel to saved.subtitleTrack
                // 上次主动关掉了字幕：这次也要关，否则默认选择会把内嵌字幕挂回来
                saved.subtitleMode == PlaybackState.MODE_NONE -> pendingTracks.textOff = true
            }
            pendingTracks.audio = saved.audioLabel to saved.audioIndex
        }

        /*
         * 已经在播同一部（典型场景：从通知点回来）。
         *
         * 这种情况跳过了 setMediaItem，`onTracksChanged` 不会再来一次回调，
         * 上面挂的待办就永远消费不掉 —— 用户会看到"画面有字幕，面板里却写着打开字幕"。
         * 直接拿播放器当前的 Tracks 把记录应用一遍，和回调里做的事完全一样。
         */
        if (alreadyOpen) applyRememberedTracks(player.currentTracks)

        // 没授权"所有文件访问"时读不到同目录的 .srt/.ass，提示一次即可
        if (visible.isEmpty() &&
            !hasFileAccess &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !settings.promptedFileAccess
        ) {
            settings.promptedFileAccess = true
            Toast.makeText(
                context,
                I18n.t("未授予「所有文件访问」，同目录字幕无法自动匹配，可在字幕面板里授权"),
                Toast.LENGTH_LONG,
            ).show()
        }

        // mediaId / 元数据存标题：后台播放时通知栏与锁屏靠它显示片名，
        // 从通知点回播放页也只靠它恢复界面上的标题
        item = item.buildUpon()
            .setMediaId(playing.title)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(playing.title)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

        // 先把 session 挂起来：播放一开始就能出通知，锁屏/蓝牙也能立刻接管。
        // 放在 if 外面是幂等的 —— Activity 被系统重建时 MediaSession 可能已经跟着服务没了，
        // 这时只补一次 startService 就能把通知栏的控件找回来（不会重置播放）
        PlaybackService.start(context)
        if (!alreadyOpen) {
            player.setMediaItem(item, startAt)
            player.prepare()
            player.playWhenReady = true
            // 再显式 play() 一次：playWhenReady 只是"准备好了就播"的意图，
            // 某些机型上（音频焦点刚被别的 App 占着、或播放器刚从 ERROR 里出来）
            // 设了也不一定真的起播，play() 会把意图重新推一遍
            if (playing.autoPlay) {
                player.play()
                playIntent = true
            }
        } else if (playing.autoPlay) {
            /*
             * 播放器里**已经是这部片**，但停着 —— 典型场景：刚从播放页退出去，
             * 又点同一部片回来（leavePlayer 会把播放器暂停，但不清 MediaItem）。
             *
             * 以前这里什么也不做（为了不打断后台播放），结果就是从主页点进来
             * 画面停在暂停状态，还得再点一下播放键。用户点了片子就是要看，补一次 play()。
             * 停在片尾（STATE_ENDED）时先回到开头，否则 play() 在片尾不起作用。
             */
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
            playIntent = true
        }
        player.setPlaybackSpeed(speed)

        // 预扫同目录剧集：顺带让"选集"按钮能显示有没有其它集
        // （列表含当前集，界面上用它来标红"正在播"）
        episodes = runCatching {
            EpisodeIndex.build(repo.folderVideos(playing.uri), playing.title)
        }.getOrDefault(emptyList())
        episodesLoading = false
    }

    /*
     * 旋转不再需要事后纠正 fillScreen：fillOverride 的 remember key 就是 isPortrait，
     * 方向一换覆盖值自动作废，新方向第一帧即默认值（横屏开、竖屏关）。
     */

    /*
     * 片头 / 片尾识别。
     *
     * 先读缓存（分析过的片子进度条上立刻有点）；没分析过就等画面起来几秒再扫，
     * 免得刚起播就和 ExoPlayer 抢解码器。扫描只抽几十上百张 64×36 的缩略图，
     * 结果是几秒钟，且一部片只做一次。
     */
    LaunchedEffect(current.uri) {
        val key = current.uri.toString()
        marks = EpisodeMarks()
        val cached = runCatching { marksStore.load(key) }.getOrNull()
        if (cached != null && cached.probed) {
            marks = cached
            return@LaunchedEffect
        }
        delay(4_000)
        // 中途切集就放弃这次分析（抽帧是阻塞的，只能靠这个回调提前收手）
        val probed = runCatching {
            MarksProbe.probe(context, current.uri, duration) {
                current.uri.toString() == key
            }
        }.getOrNull() ?: return@LaunchedEffect
        runCatching { marksStore.save(key, probed) }
        marks = probed
    }

    DisposableEffect(player) {
        // 同一部片最多自愈 2 次：坏文件在同一处反复报错时不至于无限 prepare
        var healCount = 0
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // seek / 缓冲时会回调 playing=false，但 playWhenReady 还是 true ——
                // 中央图标跟的是这个，才不会在快进的一瞬间闪成三角形
                playIntent = player.playWhenReady
            }

            override fun onTracksChanged(tracks: Tracks) {
                tracksVersion++
                // 换片后 Tracks 才可用：内嵌字幕 / 音轨的还原只能在这里做
                applyRememberedTracks(tracks)
            }

            override fun onCues(cueList: MutableList<Cue>) {
                // 有自解析时间轴时以它为准（否则时间偏移会被播放器的推送覆盖）
                if (latestTimeline.value != null) return
                subLines.value = cueList.mapNotNull { it.toSubtitleLine() }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    controlsVisible = true
                    // 播完就是播完：不循环、不自动下一集、不弹任何东西
                    handlePlaybackEnd()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // 换片（含选集）后重新给两次自愈机会
                healCount = 0
            }

            override fun onPlayerError(error: PlaybackException) {
                seekPreview = null
                val dur = player.duration.let { if (it > 0) it else duration }
                val pos = player.currentPosition.let { if (it > 0) it else position }

                /*
                 * 片尾越界不是"坏文件"。
                 *
                 * 头部时长比真实数据长的 MKV（下载不全 / 二次封装很常见）：
                 * 双击快进跳到那段不存在的尾巴上，ExoPlayer 读不到数据就抛
                 * ERROR_CODE_IO_UNSPECIFIED。以前这里弹 Toast + 回退 3 秒重新 prepare，
                 * 于是用户看到"片尾报错 → 画面卡住 → 自己又播了一遍"。
                 * 现在：记住实测片尾，按"放完了"处理，一声不响。
                 */
                if (dur > 0L && pos >= dur * END_ERROR_FRACTION) {
                    playableEndMs = maxOf(playableEndMs, pos)
                    handlePlaybackEnd()
                    return
                }

                /*
                 * 连续两次自愈都救不回来（同一处反复报错，通常是文件在这就断了）：
                 * 与其把画面永远丢在错误态，不如按"播完了"收尾 —— 有下一集给按钮，没有就退回主页。
                 * 注意这条不再弹提示：它已经不是"偶发错误"，弹了也只是骚扰。
                 */
                if (healCount >= 2) {
                    playableEndMs = maxOf(playableEndMs, pos - SEEK_END_GUARD_MS)
                    handlePlaybackEnd()
                    return
                }

                Toast.makeText(
                    context,
                    I18n.t("播放遇到问题：%s").format(error.errorCodeName),
                    Toast.LENGTH_LONG,
                ).show()
                // 片中出错（解码器/坏帧）才自愈：退回 3 秒重新 prepare 继续播
                healCount++
                val resumeAt = (pos - 3_000L).coerceAtLeast(0L)
                player.seekTo(clampSeek(resumeAt))
                player.prepare()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            // 换片/退出时别把上一部的字幕留在屏幕上
            subLines.value = emptyList()
            subLinesSecondary.value = emptyList()
        }
    }

    // 250ms 轮询比 onEvents 更好控制：进度条、缓冲、时长一次拿全
    LaunchedEffect(player) {
        var tick = 0
        while (true) {
            val real = player.currentPosition
            // 刚 seek 过：等播放器真的走到目标附近，或者等到超时，再把进度条交还给真实位置。
            // 这中间的几百毫秒就保持 position = 目标点，用户看到的是"拖到哪就定在哪"
            val hold = seekHoldMs
            if (hold != null) {
                val caughtUp = abs(real - hold) <= SEEK_HOLD_TOLERANCE_MS
                if (caughtUp || SystemClock.elapsedRealtime() >= seekHoldDeadline) {
                    seekHoldMs = null
                    position = real
                }
            } else {
                position = real
            }
            duration = player.duration.let { if (it > 0) it else 0L }
            // 视频宽高比：竖屏小窗要算"画面在黑底里止于哪一行"。同一个值反复写不会触发重组
            val videoSize = player.videoSize
            if (videoSize.width > 0 && videoSize.height > 0) {
                videoAspect = videoSize.width.toFloat() / videoSize.height
            }
            // 顺带同步画中画状态，省掉一套 PictureInPictureModeChanged 回调
            inPip = activity.isInPictureInPictureMode

            // 用户把进度拖回中间了：这次不再算"从片尾续播"，
            // 之后播放器真正播到结尾时该正常走片尾流程
            if (resumedNearEnd && duration > 0L && position < duration * 0.9f) {
                resumedNearEnd = false
            }

            // 每 5 秒自己备一次份：系统直接杀进程时 onDispose / ON_STOP 都不会走，
            // 只靠退出时保存会把最后几分钟的进度丢掉
            if (++tick >= 20) {
                tick = 0
                if (player.isPlaying) {
                    persistProgress(AppScope.io, progressStore, player, latestTarget.value)
                }
            }
            delay(250)
        }
    }

    /**
     * 外挂字幕的绘制时钟：50ms 查一次表。
     *
     * 不走 250ms 的进度轮询 —— 那点粒度会让字幕最多晚 0.25 秒出现。
     * 也只有这条路能让"字幕时间调整"瞬时生效：偏移只是把查表位置挪一下，
     * 不用重新 prepare，也不会打断声音。
     *
     * 方向：offset > 0 表示"提前"。字幕原本该在 10.0s 出现，要它 9.9s 就出现，
     * 就得在 9.9s 时按 10.0s 去查表 —— 即查询时间 = 播放位置 **+** 偏移。
     * （写成减号就会变成延后，方向正好反了。）
     */
    LaunchedEffect(timeline, subtitleOffset) {
        val table = timeline ?: return@LaunchedEffect
        val offsetMs = (subtitleOffset * 1000).toLong()
        while (true) {
            subLines.value = table.linesAt(player.currentPosition + offsetMs)
            delay(50)
        }
    }

    /**
     * 副字幕的时钟：和主字幕同一条规则（同一份时差）。
     *
     * 之所以让两条时间轴共用一个偏移：绝大多数双语字幕是同一套时间轴切出来的，
     * 主字幕调准了副字幕跟着准；各调各的反而会让两行错开。
     */
    LaunchedEffect(secondTimeline, subtitleOffset) {
        val table = secondTimeline ?: return@LaunchedEffect
        val offsetMs = (subtitleOffset * 1000).toLong()
        while (true) {
            subLinesSecondary.value = table.linesAt(player.currentPosition + offsetMs)
            delay(50)
        }
    }

    // ---------- 沉浸式全屏 + 屏幕常亮 + 铺满刘海区 ----------
    DisposableEffect(Unit) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // 画面要贴到屏幕物理边缘，不能因为水滴/刘海缩进，所以让窗口伸进 cutout。
        // 注意：setDecorFitsSystemWindows(false) 已在 MainActivity 全局设好，这里不能改，否则主页的 insets 会失效
        val originalCutoutMode =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) window.attributes.layoutInDisplayCutoutMode
            else 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    else
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = originalCutoutMode
                }
            }
            // 把手动调的亮度还原，否则回到主页还是一屏暗
            window.attributes = window.attributes.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }

    // 旋转按钮是"转过去并锁定"，所以离开播放页必须解除固定，让主页重新跟随手机方向
    val entryOrientation = remember { activity.requestedOrientation }
    DisposableEffect(Unit) {
        onDispose { activity.requestedOrientation = entryOrientation }
    }

    // ---------- 初值：亮度 / 音量 ----------
    LaunchedEffect(Unit) {
        val stored = window.attributes.screenBrightness
        brightness = if (stored < 0f) 0.5f else stored
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        volume = if (max > 0) {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
        } else 0.5f
    }

    // 退到后台：允许后台播放时只存进度、继续放；关掉开关时暂停并收掉通知。
    // 真正停播（离开播放页）走 leavePlayer。
    val latestBackgroundPlay = rememberUpdatedState(backgroundPlay)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    persistProgress(AppScope.io, progressStore, player, latestTarget.value)
                    // 不允许后台播放：锁屏 / 切到别的 App 就停，通知也一起收掉
                    if (!latestBackgroundPlay.value) {
                        runCatching { player.pause() }
                        PlaybackService.stop(context)
                    }
                }
                // 从系统设置页授权"所有文件访问"回来时刷新一次
                Lifecycle.Event.ON_RESUME -> hasFileAccess = StorageAccess.hasAllFiles(context)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            // 只存进度，不暂停：组合被销毁也可能是系统回收 Activity，
            // 这时播放任务应该留在 PlaybackService 里继续跑。
            // 主动退出走 leavePlayer()，那里会 pause + stopService。
            persistProgress(AppScope.io, progressStore, player, latestTarget.value)
            // 缩略图同理：主动退出时 leavePlayer 已经截过（同一帧走缓存，不会重复解码）；
            // 这一条兜住"直接被系统收走"的情况，位置取不到（播放器已释放）就跳过
            captureThumbnail(
                latestTarget.value,
                runCatching { player.currentPosition }.getOrDefault(0L),
            )
        }
    }

    // 拖动进度条的整个过程中都不能自动收起控制层：控制层一旦消失，Slider 会被移出组合，
    // onValueChangeFinished 永远不回调 —— 中央时间提示卡在屏幕上、右侧倒计时冻住，
    // 就是这么来的。这里用布尔量做 key（不是 seekPreview 本身），避免拖动时每帧重启协程。
    val seeking = seekPreview != null

    /**
     * 当前有没有卡片开着。
     *
     * 开着的时候控制层、中央播放键、各种角标统统隐藏 —— 只留视频画面和这张卡片。
     * 卡片自带遮罩，但遮罩是半透明的，底下的顶栏/按钮/进度条会一起透出来，
     * 看上去像"弹窗没盖住"。直接不画最干净，关掉卡片后控制层自动回来。
     */
    val anySheet = showSpeedSheet || showSubtitleSheet || showEpisodeSheet ||
        showAudioSheet || showDiagnostics

    LaunchedEffect(
        controlsVisible,
        isPlaying,
        showSpeedSheet,
        showSubtitleSheet,
        showEpisodeSheet,
        showAudioSheet,
        showDiagnostics,
        inPip,
        seeking,
    ) {
        if (controlsVisible && isPlaying && !anySheet && !inPip && !locked && !seeking) {
            delay(3500)
            controlsVisible = false
        }
    }

    // 兜底：控制层因为任何原因被收起时，把没提交的拖动落下去并清掉提示框。
    // 不然中央那个时间提示会一直挂在屏幕上，右侧倒计时也会跟着冻住。
    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) {
            seekPreview?.let {
                seekToSafely(it)
                seekPreview = null
            }
        }
    }

    LaunchedEffect(indicatorTick) {
        if (indicatorTick > 0) {
            delay(900)
            indicator = null
        }
    }

    // 「从头播放」提示：3 秒没点就自己收掉（淡出动画由 AnimatedVisibility 负责，不是瞬间消失）
    LaunchedEffect(restartPrompt) {
        if (restartPrompt) {
            delay(RESTART_PROMPT_TIMEOUT_MS)
            restartPrompt = false
        }
    }

    /**
     * 锁屏后的解锁按钮：出现 5 秒自动淡出，点一下屏幕重新唤出并重新计时。
     *
     * 用 unlockTick 而不是布尔量做 key：每次点击都会让 effect 重启，
     * 计时自然从 5 秒重新开始，不需要手动 cancel/restart 协程。
     * 解锁（locked = false）时直接收起，不再挂一个空转的协程。
     */
    LaunchedEffect(locked, unlockTick) {
        if (!locked) {
            unlockVisible = false
            return@LaunchedEffect
        }
        unlockVisible = true
        delay(UNLOCK_HINT_TIMEOUT_MS)
        unlockVisible = false
    }

    // ---------- 画中画 ----------
    // 进/出 PiP 时重置控制层：PiP 里只保留极简控件，退出后恢复完整控制层
    LaunchedEffect(inPip) {
        if (inPip) {
            locked = false
            controlsVisible = false
        } else {
            controlsVisible = true
        }
    }

    // PiP 里把播放/暂停交给系统画（RemoteAction），避免小窗口下手绘按钮点不中
    LaunchedEffect(inPip, isPlaying) {
        if (inPip) {
            runCatching {
                activity.setPictureInPictureParams(
                    buildPipParams(activity, isPlaying, player.videoSize.width, player.videoSize.height)
                )
            }
        }
    }

    BackHandler {
        when {
            showDiagnostics -> showDiagnostics = false
            showSpeedSheet -> showSpeedSheet = false
            showEpisodeSheet -> showEpisodeSheet = false
            showSubtitleSheet -> {
                showSubtitleSheet = false
                draggingSubtitle = null
            }
            showAudioSheet -> showAudioSheet = false
            locked -> {
                locked = false
                controlsVisible = true
            }
            else -> leavePlayer()
        }
    }

    val fileAccessLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasFileAccess = StorageAccess.hasAllFiles(context)
        scope.launch {
            localSubtitles = SubtitleFinder.find(context, current.uri, current.title)
        }
    }

    /**
     * 把一条外挂字幕挂成主字幕。
     *
     * **正常情况下不重建 MediaItem**。早先的写法是给 MediaItem 加 `SubtitleConfiguration`
     * 再 prepare，那是 ExoPlayer 唯一支持的"运行时换外挂字幕"方式 —— 代价是重新打开视频流，
     * 表现就是点一下字幕、画面黑一下再缓过来。
     *
     * 现在外挂字幕和副字幕走同一条路：自己解析时间轴 + 自己画（[SubtitleOverlay]），
     * 换字幕只是换一份查表数据，播放器完全不动，零卡顿。
     * 顺带把内嵌文本轨禁掉，省一份没用的解码；`onCues` 那边也就不用再判"有没有自解析时间轴"。
     *
     * 唯一例外是 TTML / DFXP 这类我们没有解析器的格式：退回 ExoPlayer，
     * 那条路必须重建 MediaItem（会有一瞬缓冲），但总比"点了没反应"好。
     */
    suspend fun applyExternal(file: File, label: String, path: String?) {
        val cached = SubtitleLoader.cacheFromFile(context, file)
        val utf8 = cached?.path?.let { File(it) }
        if (utf8 == null) {
            Toast.makeText(context, I18n.t("字幕读取失败"), Toast.LENGTH_SHORT).show()
            return
        }
        val parsed = withContext(Dispatchers.IO) { SubtitleTimeline.parse(utf8) }
        activeSubtitle = label
        externalPath = path
        embeddedLabel = null
        subtitleMode = PlaybackState.MODE_EXTERNAL
        // 换片后轨道还没加载完就点了字幕：待办里的"还原内嵌轨"会让位给这次选择，
        // 否则它在 onTracksChanged 里一执行，刚挂上的外挂就被改回内嵌
        pendingTracks.text = null
        pendingTracks.textOff = false
        if (parsed == null) {
            timeline = null
            subLines.value = emptyList()
            rebuild(
                player,
                current.uri,
                current.title,
                cached!!,
                SubtitleLoader.mimeTypeOf(file.name),
                label,
                speed,
            )
        } else {
            // 赋值后 LaunchedEffect(timeline, subtitleOffset) 会重启，下一帧就把字幕画上去
            timeline = parsed
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
        saveState()
    }

    fun loadCandidate(candidate: SubtitleCandidate) {
        scope.launch { applyExternal(candidate.file, candidate.label, candidate.file.absolutePath) }
    }

    /**
     * 选中一条内嵌字幕轨。
     *
     * 参数是整条 [TrackOption] 而不是下标：面板里的内嵌列表会滤掉"外挂兜底"那条
     * （TTML 走 MediaItem 挂载时它也会出现在文本轨里），下标就和 [textTracks] 对不上了。
     */
    fun selectEmbedded(option: TrackOption) {
        val opt = option
        timeline = null
        subLines.value = emptyList()
        activeSubtitle = null
        externalPath = null
        subtitleMode = PlaybackState.MODE_EMBEDDED
        embeddedLabel = opt.label
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(opt.group.mediaTrackGroup, opt.index))
            .build()
        saveState()
    }

    /** 「打开字幕」：优先还原上一次挂的那条外挂，没有就还原内嵌轨（再没有就挑第一条）。 */
    fun openSubtitle() {
        val prev = externalPath?.let { File(it) }?.takeIf { it.isFile && it.length() > 0L }
        if (prev != null) {
            scope.launch { applyExternal(prev, activeSubtitle ?: prev.name, prev.absolutePath) }
            return
        }
        // 别指望播放器"默认选择"的时机：显式按上次的 label 选，选不到就用当前选中的、再不行第一条
        val option = textTracks.firstOrNull { embeddedLabel != null && it.label == embeddedLabel }
            ?: textTracks.firstOrNull { it.selected }
            ?: textTracks.firstOrNull()
        if (option != null) selectEmbedded(option)
    }

    /**
     * 「关闭字幕」：禁用文本轨、列表在面板里向上折叠。
     *
     * 刻意**不清** activeSubtitle / externalPath / embeddedLabel —— 它们只是"上次用的是哪条"，
     * 再点「打开字幕」要能直接还原。落盘时 [saveState] 按 MODE_NONE 存，所以下次进来仍是关闭。
     */
    fun closeSubtitle() {
        subtitleMode = PlaybackState.MODE_NONE
        timeline = null
        subLines.value = emptyList()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        saveState()
    }

    /**
     * 副字幕（双语）：只解析时间轴，**不动播放器**。
     *
     * 这一点很关键：副字幕是叠加层，换它不需要重建 MediaItem ——
     * 重建会打断声音、丢掉缓冲，而"换一条中文字幕"这种操作应该是瞬时的。
     */
    suspend fun loadSecondaryFile(file: File, label: String, path: String) {
        val cached = SubtitleLoader.cacheFromFile(context, file)
        if (cached == null) {
            Toast.makeText(context, I18n.t("副字幕读取失败"), Toast.LENGTH_SHORT).show()
            return
        }
        loadSecondTimeline(cached.path?.let { File(it) }, label, path)
        lastSecondPath = path
        if (secondTimeline == null) {
            Toast.makeText(context, I18n.t("这条字幕解析不出时间轴"), Toast.LENGTH_SHORT).show()
        }
        saveState()
    }

    fun loadSecondary(candidate: SubtitleCandidate) {
        scope.launch { loadSecondaryFile(candidate.file, candidate.label, candidate.file.absolutePath) }
    }

    /** 「打开副字幕」：还原上次那条；没有就只把列表展开让用户挑。 */
    fun openSecondary() {
        val prev = lastSecondPath?.let { File(it) }?.takeIf { it.isFile && it.length() > 0L }
        if (prev != null) scope.launch { loadSecondaryFile(prev, prev.name, prev.absolutePath) }
    }

    fun closeSecondary() {
        // 记住路径：面板里再点「打开副字幕」能直接还原
        lastSecondPath = secondPath ?: lastSecondPath
        secondTimeline = null
        secondLabel = null
        secondPath = null
        subLinesSecondary.value = emptyList()
        saveState()
    }

    /** 「从文件加载字幕…」：转存到 filesDir、记进 DB，然后立刻挂上。 */
    fun addCustomSubtitle(role: Int, uri: Uri) {
        scope.launch {
            val saved = SubtitleLoader.toPersistentUtf8(context, uri)
            if (saved == null) {
                Toast.makeText(context, I18n.t("字幕读取失败"), Toast.LENGTH_SHORT).show()
                return@launch
            }
            val (name, file) = saved
            val entry = ExtraSubtitle(
                videoUri = current.uri.toString(),
                role = role,
                path = file.absolutePath,
                label = name,
                mime = SubtitleLoader.mimeTypeOf(name),
            )
            extraStore.add(entry)
            if (role == ExtraSubtitle.ROLE_PRIMARY) {
                customSubtitles = extraStore.list(entry.videoUri, role)
                applyExternal(file, name, entry.path)
            } else {
                customSecondary = extraStore.list(entry.videoUri, role)
                loadSecondaryFile(file, name, entry.path)
            }
        }
    }

    /** 删除一条自行加载的字幕（连同 filesDir 里的副本）。 */
    fun deleteCustomSubtitle(entry: ExtraSubtitle) {
        scope.launch {
            extraStore.remove(entry.videoUri, entry.role, entry.path)
            SubtitleLoader.deletePersistent(context, entry.path)
            if (entry.role == ExtraSubtitle.ROLE_PRIMARY) {
                customSubtitles = extraStore.list(entry.videoUri, entry.role)
                // 正在播的这条被删了：直接关掉，别让画面停在一个已不存在的文件上
                if (externalPath == entry.path) {
                    externalPath = null
                    activeSubtitle = null
                    closeSubtitle()
                }
            } else {
                customSecondary = extraStore.list(entry.videoUri, entry.role)
                if (secondPath == entry.path) {
                    closeSecondary()
                    // 文件已经删了，别让「打开副字幕」再去还原它
                    lastSecondPath = null
                }
            }
        }
    }

    // 自行加载字幕：主 / 副各一个选择器，选完落到 filesDir 并记进 DB。
    // 放在这里而不是文件开头，是因为它们要调用下面这些本地函数（Kotlin 的本地函数必须先声明后使用）。
    val subtitlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) addCustomSubtitle(ExtraSubtitle.ROLE_PRIMARY, uri)
    }
    val secondaryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) addCustomSubtitle(ExtraSubtitle.ROLE_SECONDARY, uri)
    }

    /**
     * 选集换片：先把当前进度落盘（否则这段进度会被记到新片头上），
     * 再改 current —— 真正的 setMediaItem / prepare 由 LaunchedEffect(current.uri) 做，
     * 所以这里只管"切目标 + 清掉上一集的临时状态"。
     */
    fun switchEpisode(episode: Episode) {
        showEpisodeSheet = false
        if (episode.item.uri == current.uri) return

        persistProgress(AppScope.io, progressStore, player, current)
        // 上一集的字幕 / 音轨 / 画面大小也要存下来，回头跳回去还是原样
        saveState()
        player.pause()
        seekPreview = null
        position = 0L
        duration = 0L
        subLines.value = emptyList()
        subLinesSecondary.value = emptyList()
        secondTimeline = null
        secondLabel = null
        secondPath = null
        lastSecondPath = null
        activeSubtitle = null
        // 上一集的片尾状态不能带到下一集（否则「下一集」按钮会残留一帧）
        finished = false
        nextEpisode = null
        restartPrompt = false
        resumedNearEnd = false
        playableEndMs = 0L
        holdBoost = false
        // 小窗里那一帧属于上一集，不能带过去
        previewFrame = null
        // 时间轴跟着上一集作废，新的一集由 LaunchedEffect(current.uri) 重新解析
        timeline = null
        current = PlayTarget(episode.item.uri, episode.item.title)
    }

    // 字幕位置：横竖屏各一份。旋转时只是换一个 State 数据源，
    // 所以"横屏最低 → 转竖屏 40%"会自动生效，转回去也回到原来的值。
    val subtitleBottom = if (isPortrait) subtitleBottomPortrait else subtitleBottomLandscape

    /*
     * 起播后把整部片的画面按 30 秒一格预取一遍（[FrameCache]）。
     *
     * 之前是拖到哪儿现解哪儿，一帧几十毫秒，手指停下要等半秒才出图。
     * 现在拖动时绝大多数位置直接读缓存，剩下的冷门位置才现解。
     *
     * - 用 duration 做 key：还不知道时长时不跑，知道了才开始；
     * - 换集时 key 一变，协程自动取消，不会把上一集继续取完；
     * - 从当前播放位置往后取，再到片头补前面的格子 —— 拖动多半是往前找剧情。
     */
    LaunchedEffect(current.uri, duration) {
        val total = duration
        if (total <= 0L) return@LaunchedEffect
        delay(PREFETCH_DELAY_MS)
        runCatching { FrameCache.prefetch(context, current.uri, total, player.currentPosition) }
    }

    /*
     * 拖动进度条时，取"目标位置"那一帧。
     *
     * 先问预取缓存：命中就**立刻**显示（最多 30ms 防抖），不必再解一次码。
     * 没命中（预取还没扫到那一段 / 被取消过）才退回现解，仍保留 120ms 停顿
     * —— 解一帧要几十毫秒，一路解下来会明显卡手。
     */
    val previewWidthPx = with(LocalDensity.current) { PREVIEW_WIDTH.roundToPx() }
    LaunchedEffect(seekPreview, current.uri) {
        val at = seekPreview ?: return@LaunchedEffect
        delay(PREVIEW_CACHE_DEBOUNCE_MS)
        val cached = withContext(Dispatchers.IO) {
            // 只接受 ±1 格（30 秒）以内的：预取还没扫到那一段时，
            // 拿一张相差好几分钟的画面冒充"当前进度"比不给还糟，不如现解一帧
            runCatching {
                FrameCache.frameNear(context, current.uri, at, maxGapMs = FrameCache.STEP_MS)
            }.getOrNull()
        }
        if (cached != null) {
            previewFrame = cached
            return@LaunchedEffect
        }
        delay(120 - PREVIEW_CACHE_DEBOUNCE_MS)
        previewFrame = withContext(Dispatchers.IO) {
            runCatching { VideoFrames.frame(context, current.uri, at, previewWidthPx) }.getOrNull()
        }
    }

    // ---------- 画面 ----------
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            // 小窗的坐标原点就是这里：整页尺寸拿来做边界夹取
            .onGloballyPositioned { pageSize = it.size }
    ) {
        // 竖屏时窗口伸进了水滴区，顶栏必须自己让开，否则标题和右侧两个按钮会被挡住
        val topInset = if (isPortrait) {
            val cutout = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
            val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            maxOf(cutout, statusBar)
        } else {
            0.dp
        }

        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    // 初值按当前方向给：横屏进来就是铺满，不会先闪一帧带黑边的画面
                    // （方向变了以后由下面的 update 跟随 fillScreen 重设）
                    resizeMode = if (fillScreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    // 字幕由 SubtitleOverlay 自己画，避免 ASS 自带样式覆盖用户设置
                    subtitleView?.visibility = View.GONE
                }
            },
            update = { view ->
                view.player = player
                /*
                 * 开 = ZOOM：等比放大到"刚好铺满屏幕"，去掉黑边。
                 * 关 = FIT：等比缩放到屏幕内，整幅画面完整，黑边可能出现在上下、也可能在左右
                 *      （片源自带黑边的宽银幕电影，两种黑边会同时存在）。
                 *
                 * 两者都是**等比**缩放 —— 绝不用 FILL 去拉伸变形。
                 * ZOOM 是"铺满"的唯一办法：黑边要被去掉，多出来的那一截画面就必然在屏幕之外。
                 * 换来的好处是没有拉伸、没有走形，这也是所有播放器「填充」的通用做法。
                 */
                val mode = if (fillScreen) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                else AspectRatioFrameLayout.RESIZE_MODE_FIT
                if (view.resizeMode != mode) view.resizeMode = mode
                view.subtitleView?.visibility = View.GONE
            },
            modifier = Modifier.fillMaxSize(),
        )

        SubtitleOverlay(
            primary = subLines,
            secondary = subLinesSecondary,
            scale = subtitleScale,
            // 基准 = 屏幕真实短边（横竖屏同一个数），同倍率下字号严格相等
            baseSizePx = subtitleBasePx,
            // 当前方向对应的那一份（旋转后自动换成另一份）
            bottomFraction = subtitleBottom,
            style = SubtitleStyle(
                color = subtitleColor,
                outline = subtitleOutline,
                background = subtitleBackground,
            ),
            // 拖动滑块时若当前没有字幕，补一行示例，保证能立刻看到效果
            previewEnabled = draggingSubtitle != null,
            // ASS 的淡入淡出 / \move 要按播放位置逐帧算，不能等 50ms 的字幕查表
            nowMs = {
                player.currentPosition + (subtitleOffset * 1000).toLong()
            },
        )

        // 播放/暂停：画面正中央，纯白三角/双竖线，无圆形底。
        // 画在手势层下面，点击由 PlaybackGestureLayer 判定，避免挡住横滑快进。
        AnimatedVisibility(
            // 片尾 / 「从头播放」提示存在时让位给它们，别两个按钮叠在一起
            visible = controlsVisible && !locked && !inPip && seekPreview == null &&
                draggingSubtitle == null && !finished && !restartPrompt && !anySheet,
            enter = Motion.Enter,
            exit = Motion.Exit,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier.size(PLAY_HIT_SIZE),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (playIntent) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playIntent) tr("暂停") else tr("播放"),
                    tint = Color.White,
                    modifier = Modifier.size(PLAY_ICON_SIZE),
                )
            }
        }

        PlaybackGestureLayer(
            locked = locked,
            enabled = !inPip,
            durationProvider = { duration },
            positionProvider = { player.currentPosition },
            brightnessProvider = { brightness },
            volumeProvider = { volume },
            // 只有真在播、且没播完（也没有弹窗挡着）时才允许"按住倍速"
            canHoldBoostProvider = { isPlaying && !finished && player.playbackState != Player.STATE_ENDED },
            onHoldBoostStart = {
                if (!holdBoost) {
                    holdBoost = true
                    player.setPlaybackSpeed(HOLD_BOOST_SPEED)
                }
            },
            onHoldBoostEnd = {
                if (holdBoost) {
                    holdBoost = false
                    // 恢复用户自己选的倍速，而不是记"按住之前那一下"——
                    // 拖动倍速面板恰好发生在按住期间也不会串
                    player.setPlaybackSpeed(speed)
                }
            },
            onSingleTap = {
                // 「从头播放」还在屏上：这一下只用来把它收掉，不顺手切控制层
                if (restartPrompt) restartPrompt = false else controlsVisible = !controlsVisible
            },
            onCenterButtonTap = {
                when {
                    // 提示在屏上时，点中央只收提示
                    restartPrompt -> restartPrompt = false
                    // 片尾：中央是「下一集」按钮，由它自己的 onClick 处理
                    finished -> Unit
                    controlsVisible && !locked && !inPip -> {
                        // 先切图标再让播放器动作：onIsPlayingChanged 要等解码器真正起/停才回调，
                        // 冷启动或 buffering 时会晚几十到几百毫秒，肉眼就是"按了没反应"
                        if (player.playbackState == Player.STATE_ENDED) {
                            // 已经播到结尾：再"播放"没有意义，直接从头开始
                            restartFromStart()
                        } else {
                            // 用 playIntent 判断：seek 缓冲期间 isPlaying 是 false，但用户没暂停
                            val willPlay = !playIntent
                            if (willPlay) player.play() else player.pause()
                            isPlaying = willPlay
                            playIntent = willPlay
                        }
                    }
                    else -> controlsVisible = true
                }
            },
            centerTapHalfSize = PLAY_HIT_SIZE / 2,
            // 控制层收起时，中央那 108dp 不再是"即时响应的播放键"——它和别处一样，
            // 单击只是唤醒 UI（要等双击窗口过去，见 PlaybackGestureLayer）
            centerButtonActiveProvider = { controlsVisible && !locked && !inPip },
            onDoubleTapLeft = {
                seekToSafely(player.currentPosition - STEP_MS)
                indicator = Indicator.Seek((-STEP_MS / 1000).toInt())
                indicatorTick++
            },
            onDoubleTapCenter = {
                if (player.playbackState == Player.STATE_ENDED) {
                    restartFromStart()
                } else {
                    val willPlay = !playIntent
                    if (willPlay) player.play() else player.pause()
                    isPlaying = willPlay
                    playIntent = willPlay
                }
                indicator = Indicator.PlayPause(playIntent)
                indicatorTick++
            },
            onDoubleTapRight = {
                val target = player.currentPosition + STEP_MS
                // 片尾最后两秒：再快进只会踩到"不存在的数据"上（见 END_ERROR_FRACTION 的注释），
                // 直接按播完处理，省掉一次没必要的报错和自愈
                if (isAtEnd(target)) {
                    handlePlaybackEnd()
                } else {
                    seekToSafely(target)
                    indicator = Indicator.Seek((STEP_MS / 1000).toInt())
                    indicatorTick++
                }
            },
            onSeekPreview = { seekPreview = it },
            onSeekCommit = { seekToSafely(it) },
            onBrightness = {
                brightness = it
                applyBrightness(window, it)
                indicator = Indicator.Brightness(it)
                indicatorTick++
            },
            onVolume = {
                volume = it
                applyVolume(audioManager, it)
                indicator = Indicator.Volume(it)
                indicatorTick++
            },
            // 识别区整体往里缩一圈：从屏幕边缘起手的事件交给系统（返回 / 回桌面 / 拉通知栏），
            // 不会被当成快进、音量或亮度
            modifier = Modifier
                .fillMaxSize()
                .padding(gestureSafePadding()),
        )

        // ---------- 片头 / 片尾的两个动作 ----------
        // 列表里紧挨着的下一集：不等播完就算出来，片尾一到就能给按钮
        val nextUp = remember(episodes, current.uri) {
            val index = episodes.indexOfFirst { it.item.uri == current.uri }
            if (index >= 0) episodes.getOrNull(index + 1) else null
        }
        val nextTarget = nextEpisode ?: nextUp
        // 识别到片尾 → 以片尾起点为界；没识别到 → 播到 97%
        val outroPoint = marks.outroStartMs.takeIf { it > 0L && it < duration }
        val nextPoint = outroPoint
            ?: if (duration > 0L) (duration * NEXT_EPISODE_FALLBACK_FRACTION).toLong() else Long.MAX_VALUE
        val nextReady = nextTarget != null &&
            (finished || (duration > 0L && position >= nextPoint))
        // 片头区间内（留 1.5 秒余量：片头马上要结束了就别再弹）
        val skipIntroReady = marks.hasIntro && !finished &&
            position >= marks.introStartMs && position < marks.introEndMs - 1_500L
        // 动作按钮（跳过片头 / 下一集）的进出：淡入 + 轻微放大，用全局动效 Token，
// 免得这里 180ms、别处 200ms，同一类动作手感不一致
val actionEnter = Motion.Enter
        val actionExit = Motion.Exit
        // 用户点了按钮右上角的「×」：这一集里不再弹（换集时随 current.uri 一起复位）
        var introClosed by remember(current.uri) { mutableStateOf(false) }
        var nextClosed by remember(current.uri) { mutableStateOf(false) }
        val actionsVisible = !locked && !inPip && !anySheet

        // 从 ≥95% 续播进来：给一次"从头看"的机会，3 秒不点就淡出
        AnimatedVisibility(
            visible = restartPrompt && !locked && !inPip && !finished && !anySheet,
            enter = actionEnter,
            exit = actionExit,
            modifier = Modifier.align(Alignment.Center),
        ) {
            CenterActionButton(
                icon = Icons.Rounded.Replay,
                label = tr("从头播放"),
                onClick = {
                    restartFromStart()
                    restartPrompt = false
                },
            )
        }

        // 跳过片头：片头区间内一直挂着，不跟控制层一起收起。
        // 两个按钮在同一个 Column 里竖着排：横屏落在左下角（进度条上方），竖屏底部居中。
        // 横屏不压中间画面 —— 那是主角，按钮只是顺手的入口
        Column(
            modifier = Modifier
                .align(
                    if (isPortrait) Alignment.BottomCenter else Alignment.BottomStart
                )
                .padding(
                    start = if (isPortrait) 0.dp else actionSidePadding,
                    end = if (isPortrait) 0.dp else actionSidePadding,
                    bottom = actionBottomPadding,
                ),
            horizontalAlignment = if (isPortrait) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(
                visible = skipIntroReady && !introClosed && actionsVisible,
                enter = actionEnter,
                exit = actionExit,
            ) {
                CenterActionButton(
                    icon = Icons.Rounded.FastForward,
                    label = tr("跳过片头"),
                    onClose = { introClosed = true },
                    onClick = { seekToSafely(marks.introEndMs) },
                )
            }

            // 下一集：识别到片尾时刚进片尾就出现，否则播到 97% 出现。
            // 不写下集片名（`S01E05` 那种）—— 按下去自然就知道跳到哪一集，
            // 多一行字只会把按钮撑大、还多挡一块画面
            AnimatedVisibility(
                visible = nextReady && !nextClosed && actionsVisible,
                enter = actionEnter,
                exit = actionExit,
            ) {
                CenterActionButton(
                    icon = Icons.Rounded.SkipNext,
                    label = tr("下一集"),
                    compact = true,
                    onClose = { nextClosed = true },
                    onClick = { nextTarget?.let { switchEpisode(it) } },
                )
            }
        }

        // 按住倍速时的角标：明确告诉用户"现在是 3 倍速"，松手就恢复
        AnimatedVisibility(
            visible = holdBoost && !inPip && !anySheet,
            enter = fadeIn(Motion.Fast),
            exit = fadeOut(Motion.Fast),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 72.dp + topInset),
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(30.dp),
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr("%sx 倍速播放").format(trimSpeed(HOLD_BOOST_SPEED)),
                        color = Color.White,
                        fontSize = 13.sp,
                    )
                }
            }
        }

        // ---------- 控制层 ----------
        AnimatedVisibility(
            // 调字幕时把控制层一起淡出，避免底部渐变压暗字幕、影响预览判断
            visible = controlsVisible && !locked && !inPip && draggingSubtitle == null && !anySheet,
            enter = Motion.FadeIn,
            exit = Motion.FadeOut,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.65f),
                                0.3f to Color.Transparent,
                                0.62f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.82f),
                            )
                        )
                ) {
                    // 顶栏：返回 · 标题 · 诊断 · 后台播放 · 画中画
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 6.dp, top = 6.dp + topInset),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { leavePlayer() }) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = tr("返回"),
                                tint = Color.White,
                            )
                        }
                        Text(
                            current.title,
                            color = Color.White,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { showDiagnostics = true }) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = tr("媒体诊断"),
                                tint = Color.White,
                            )
                        }
                        // 后台播放开关：红色 = 允许（切到后台 / 锁屏继续放），白色 = 关闭
                        IconButton(onClick = {
                            backgroundPlay = !backgroundPlay
                            settings.backgroundPlay = backgroundPlay
                            // 之前关掉开关时服务被收掉了，这里重新挂上，通知栏才会回来
                            if (backgroundPlay) PlaybackService.start(context)
                            Toast.makeText(
                                context,
                                if (backgroundPlay) I18n.t("已允许后台播放") else I18n.t("关闭后台播放：离开界面即暂停"),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }) {
                            Icon(
                                Icons.Rounded.Headphones,
                                contentDescription = if (backgroundPlay) tr("后台播放已开启") else tr("后台播放已关闭"),
                                tint = if (backgroundPlay) MaterialTheme.colorScheme.primary else Color.White,
                            )
                        }
                        IconButton(onClick = {
                            runCatching {
                                activity.enterPictureInPictureMode(
                                    buildPipParams(
                                        activity,
                                        isPlaying,
                                        player.videoSize.width,
                                        player.videoSize.height,
                                    )
                                )
                            }
                        }) {
                            Icon(
                                Icons.Rounded.PictureInPictureAlt,
                                contentDescription = tr("画中画"),
                                tint = Color.White,
                            )
                        }
                    }

                    Spacer(Modifier.weight(1f))

                    // 功能按钮：只留图标，靠右紧凑排列。
                    // 6 个按钮 × 42dp = 262dp；可用宽度不足 280dp（分屏/超窄屏）时缩到 36dp，
                    // 否则最左边那个会被裁掉
                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .padding(end = 10.dp, bottom = 2.dp),
                    ) {
                        val buttonSize = if (maxWidth < 280.dp) 36.dp else 42.dp
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FeatureButton(
                                icon = Icons.Rounded.Speed,
                                description = tr("倍速 %sx").format(trimSpeed(speed)),
                                active = speed != 1f,
                                size = buttonSize,
                            ) { showSpeedSheet = true }
                            FeatureButton(
                                icon = Icons.Rounded.Subtitles,
                                description = tr("字幕"),
                                size = buttonSize,
                            ) { showSubtitleSheet = true }
                            FeatureButton(
                                icon = Icons.Rounded.MusicNote,
                                description = tr("音轨"),
                                size = buttonSize,
                            ) { showAudioSheet = true }
                            FeatureButton(
                                icon = Icons.Rounded.ScreenRotation,
                                description = if (orientationLocked) tr("旋转（长按解除方向锁定）") else tr("旋转"),
                                active = orientationLocked,
                                size = buttonSize,
                                onClick = {
                                    // 单击：转过去并锁定，不再跟随手机
                                    rotateAndLock(activity)
                                    orientationLocked = true
                                },
                                onLongClick = {
                                    // 长按：解除锁定，恢复跟随手机；按钮随之回到白色
                                    activity.requestedOrientation = entryOrientation
                                    if (orientationLocked) {
                                        orientationLocked = false
                                        Toast.makeText(context, I18n.t("已解除方向锁定"), Toast.LENGTH_SHORT).show()
                                    }
                                },
                            )
                            FeatureButton(
                                icon = Icons.Rounded.AspectRatio,
                                description = tr("画面大小"),
                                active = fillScreen,
                                size = buttonSize,
                            ) {
                                // 只改当前这一次：覆盖值随方向失效，转个方向回来又是该方向的默认值。
                                // 不落盘 —— 「放大」是跟着屏幕形状走的显示策略，不是某部片的偏好
                                fillOverride = !fillScreen
                            }
                            // 选集：同目录同剧的其它文件，点一条直接换片
                            // （不放 active 红色：其它按钮的红色表示"状态被改过"，这里没有这种语义）
                            // PlaylistPlay 图标本身线条细、留白多，放大一号才和其余按钮等重
                            FeatureButton(
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                description = tr("选集"),
                                size = buttonSize,
                                iconScale = 0.6f,
                            ) { showEpisodeSheet = true }
                        }
                    }

                    // 进度条
                    val shownPosition = seekPreview ?: position
                    val fraction = if (duration > 0) {
                        (shownPosition.toFloat() / duration).coerceIn(0f, 1f)
                    } else 0f

                    // 时间文本宽度必须锁死：拖动时位数会变（0:09 → 1:02:03），
                    // 文本一变宽，带 weight 的 Slider 可分配宽度就变，起点左右跳 —— 这就是左侧端点抖动的根因。
                    // 用等宽数字（tnum）+ 按时长格式预量一次固定宽度，彻底消除。
                    val timeMeasurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val timeStyle = remember { TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum") }
                    /** 剩余时长带负号，宽度也要一起量进去，否则切换时左端点还是会动。 */
                    fun remainingText(ms: Long): String =
                        "-" + formatDuration(ms.coerceAtLeast(0L))
                    val timeWidth = remember(timeMeasurer, duration, density) {
                        val longest = listOf(
                            formatDuration(duration),
                            remainingText(duration),
                            "0:00",
                            "0:00:00",
                        ).maxOf { timeMeasurer.measure(it, timeStyle).size.width }
                        with(density) { longest.toDp() }
                    }

                    // 进度条上的点：片头起 / 片头止 / 片尾起（没识别到就不画）
                    val markFractions = remember(marks, duration) {
                        if (duration <= 0L) {
                            emptyList()
                        } else {
                            buildList {
                                if (marks.hasIntro) {
                                    add((marks.introStartMs.toFloat() / duration).coerceIn(0f, 1f))
                                    add((marks.introEndMs.toFloat() / duration).coerceIn(0f, 1f))
                                }
                                if (marks.hasOutro) {
                                    add((marks.outroStartMs.toFloat() / duration).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            formatDuration(shownPosition),
                            style = timeStyle,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.width(timeWidth),
                        )
                        MarkedSlider(
                            value = fraction,
                            markers = markFractions,
                            onValueChange = { seekPreview = (it * duration).toLong() },
                            onValueChangeFinished = {
                                seekPreview?.let { seekToSafely(it) }
                                seekPreview = null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                                // 小窗要"跟着拖动点走"，就得知道进度条自己落在屏幕的哪儿
                                .onGloballyPositioned { layout ->
                                    val bounds = layout.boundsInRoot()
                                    sliderLeft = bounds.left
                                    sliderTop = bounds.top
                                    sliderWidth = bounds.width
                                },
                        )
                        // 右侧时长：点一下在"总时长 / 剩余时长"之间切换（进度条右侧是它）
                        Box(
                            modifier = Modifier
                                .width(timeWidth)
                                .height(26.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { showRemaining = !showRemaining },
                            contentAlignment = Alignment.CenterEnd,
                        ) {
                            Text(
                                if (showRemaining) remainingText(duration - shownPosition)
                                else formatDuration(duration),
                                style = timeStyle,
                                color = Color.White.copy(alpha = 0.7f),
                                maxLines = 1,
                                textAlign = TextAlign.End,
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                // 锁定按钮放在水平中线左右两侧，方便双手任一侧拇指点。
                // 竖屏时只留左键：右手拇指在竖屏下正好压在右侧边缘，容易误触
                LockSideButton(
                    modifier = Modifier.align(Alignment.CenterStart),
                    icon = Icons.Rounded.Lock,
                    description = tr("锁定"),
                ) {
                    locked = true
                    controlsVisible = false
                }
                if (!isPortrait) {
                    LockSideButton(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        icon = Icons.Rounded.Lock,
                        description = tr("锁定"),
                    ) {
                        locked = true
                        controlsVisible = false
                    }
                }
            }
        }

        /*
         * 拖动进度条时的小窗：显示"拖到的位置"是什么画面。
         *
         * 画在控制层**之后**（盖在渐变之上），否则底部那条黑色渐变会把它压暗。
         * 它不接受任何触摸（没有 clickable），手指继续拖滑杆不受影响。
         *
         * 位置规则见 [scrubPreviewRect]：
         * - 横屏悬浮在进度条上方、横向跟着拖动点走（夹在屏幕内）；
         * - 竖屏塞进画面下方那块黑区，黑区不够就干脆不显示 —— 绝不压画面 / 进度条 / 按钮。
         */
        val previewAt = seekPreview
        if (previewAt != null && !inPip && pageSize.width > 0) {
            val previewDensity = LocalDensity.current
            val box = scrubPreviewRect(
                portrait = isPortrait,
                containerWidth = pageSize.width,
                containerHeight = pageSize.height,
                sliderLeft = sliderLeft,
                sliderWidth = sliderWidth,
                sliderTop = sliderTop,
                fraction = if (duration > 0) previewAt.toFloat() / duration else 0f,
                videoAspect = videoAspect,
                fillScreen = fillScreen,
                // 竖屏底部这块留给动作按钮 / 进度条，小窗不许越过去
                bottomReserved = pageSize.height -
                    with(previewDensity) { actionBottomPadding.toPx() },
                widthPx = with(previewDensity) { PREVIEW_WIDTH.roundToPx() },
                heightPx = with(previewDensity) { PREVIEW_HEIGHT.roundToPx() },
                marginPx = with(previewDensity) { 8.dp.toPx() },
                clearancePx = with(previewDensity) { PREVIEW_CLEARANCE.toPx() },
                // 黑区矮于 56dp 就不画：那么小的一条里塞个窗，还不如没有
                minBandPx = with(previewDensity) { 56.dp.toPx() },
            )
            if (box != null) {
                ScrubPreview(
                    bitmap = previewFrame,
                    positionMs = previewAt,
                    modifier = Modifier
                        .offset { IntOffset(box.left, box.top) }
                        .size(
                            with(previewDensity) { box.width.toDp() },
                            with(previewDensity) { box.height.toDp() },
                        ),
                )
            }
        }

        /*
         * 锁定状态下的"点屏幕"。
         *
         * 锁屏时手势层整层不接管事件（见 PlaybackGestureLayer 的 active），
         * 所以这里铺一层只认单击的透明层：不显隐控制层、不暂停播放，
         * 唯一作用是让解锁按钮重新浮出来并重置 5 秒倒计时。
         * 它排在解锁按钮之前 —— Compose 里后画的先吃到触摸，按钮依然点得到。
         */
        if (locked && !inPip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { unlockTick++ }
                    }
            )
        }

        // 锁定后：中线两侧保留解锁入口（竖屏同样只留左侧），5 秒不点就淡出。
        // 淡出用慢一点的 Motion.Slow（320ms）而不是直接置 false，否则按钮是"啪"地一下消失。
        AnimatedVisibility(
            visible = locked && unlockVisible && !inPip,
            enter = fadeIn(Motion.Normal),
            exit = fadeOut(Motion.Slow),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize()) {
                LockSideButton(
                    modifier = Modifier.align(Alignment.CenterStart),
                    icon = Icons.Rounded.LockOpen,
                    description = tr("解锁"),
                    dim = true,
                ) {
                    locked = false
                    controlsVisible = true
                }
                if (!isPortrait) {
                    LockSideButton(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        icon = Icons.Rounded.LockOpen,
                        description = tr("解锁"),
                        dim = true,
                    ) {
                        locked = false
                        controlsVisible = true
                    }
                }
            }
        }

        // 画中画：只留一个"点哪都能暂停/继续"的透明层 + 暂停时的图标
        if (inPip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures {
                            val willPlay = !isPlaying
                            if (willPlay) player.play() else player.pause()
                            isPlaying = willPlay
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (!isPlaying) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = tr("继续播放"),
                        tint = Color.White,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(6.dp),
                    )
                }
            }
        }

        seekPreview?.let { targetPos ->
            val deltaMs = targetPos - position
            // 提示框宽度按"最长可能的文本"预量一次并锁死：
            // 拖动时文本会在 0:09 / 1:02:03 / +0:05 / +1:02:03 之间变，
            // 不锁宽的话整个框会跟着字数忽大忽小
            val measurer = rememberTextMeasurer()
            val boxDensity = LocalDensity.current
            val bigStyle = remember {
                TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                )
            }
            val smallStyle = remember {
                TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum")
            }
            val boxWidth = remember(duration, measurer, boxDensity) {
                val positionText = listOf(formatDuration(duration), "0:00", "0:00:00")
                    .maxOf { measurer.measure(it, bigStyle).size.width }
                val deltaText = listOf(
                    "+" + formatDuration(duration),
                    "-" + formatDuration(duration),
                    "+0:00",
                ).maxOf { measurer.measure(it, smallStyle).size.width }
                // 左右各 22dp 内边距 + 2dp 余量，防止字体 fallback 差一两个像素被裁
                with(boxDensity) { maxOf(positionText, deltaText).toDp() } + 48.dp
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(boxWidth)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            ) {
                Text(
                    formatDuration(targetPos),
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    (if (deltaMs >= 0) "+" else "-") + formatDuration(abs(deltaMs)),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (!anySheet) indicator?.let {
            IndicatorOverlay(
                indicator = it,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 72.dp + topInset),
            )
        }

        // ---------- 卡片 ----------
        // 横屏：全部从右侧滑出。竖屏：倍速/字幕/选集从底部弹出（约 1/3 屏高），
        // 诊断仍从左侧滑出并占满高度 —— 诊断内容最长，底部三分之一放不下。
        val diagnosticsPlacement = if (isPortrait) PanelPlacement.Start else PanelPlacement.End

        EpisodePanel(
            visible = showEpisodeSheet,
            placement = sheetPlacement,
            heightFraction = sheetHeight,
            episodes = episodes,
            currentUri = current.uri.toString(),
            loading = episodesLoading,
            onSelect = { switchEpisode(it) },
            onDismiss = { showEpisodeSheet = false },
        )

        SubtitlePanel(
            visible = showSubtitleSheet,
            placement = sheetPlacement,
            // 竖屏时和倍速卡片一样高（约 1/3 屏），不再占满整屏
            heightFraction = sheetHeight,
            // 内嵌板块严格只放文件自带的轨：TTML 兜底挂上去的那条是"外挂"，
            // 它已经列在外挂板块里了，再在这儿出现一次会让人以为文件里有两套字幕
            embeddedTracks = textTracks.filterNot {
                subtitleMode == PlaybackState.MODE_EXTERNAL && it.label == activeSubtitle
            },
            embeddedLabel = if (subtitleMode == PlaybackState.MODE_EMBEDDED) embeddedLabel else null,
            // 字幕关闭时列表折叠，按钮显示「打开字幕」
            subtitleOpen = subtitleMode != PlaybackState.MODE_NONE,
            // 「字幕时间」那行提示要区分"没挂字幕 / 内嵌 / 外挂解析失败"三种情况
            subtitleEmbedded = subtitleMode == PlaybackState.MODE_EMBEDDED,
            candidates = localSubtitles,
            // 只有真的在放外挂字幕时才高亮候选行，否则内嵌轨道和它会被同时选中
            activeSubtitle = if (subtitleMode == PlaybackState.MODE_EXTERNAL) activeSubtitle else null,
            customSubtitles = customSubtitles,
            activeCustomPath = if (subtitleMode == PlaybackState.MODE_EXTERNAL) externalPath else null,
            secondaryOpen = secondPath != null,
            secondaryLabel = secondLabel,
            secondaryPath = secondPath,
            secondaryCustom = customSecondary,
            hasFileAccess = hasFileAccess,
            // 字号 / 位置滑杆并入面板底部；拖动时面板淡出，只留滑杆做实时预览
            scale = subtitleScale,
            bottom = subtitleBottom,
            offset = subtitleOffset,
            color = subtitleColor,
            outline = subtitleOutline,
            background = subtitleBackground,
            // 0 表示这部片现在挂的字幕没有可用时间轴（内嵌轨道 / 解析失败），时差按钮对它无效
            timelineEntries = timeline?.size ?: 0,
            dragging = draggingSubtitle,
            onDragChange = {
                if (it == null) {
                    // 松手才落盘：这份值既是这部片的状态，也顺手成为新片的默认值。
                    // 位置只更新"当前方向"那一份，另一个方向保持原样
                    settings.subtitleScale = subtitleScale.floatValue
                    if (isPortrait) {
                        settings.subtitleBottomPortrait = subtitleBottomPortrait.floatValue
                    } else {
                        settings.subtitleBottomLandscape = subtitleBottomLandscape.floatValue
                    }
                    saveState()
                }
                draggingSubtitle = it
            },
            onScaleChange = { subtitleScale.floatValue = it },
            onBottomChange = {
                if (isPortrait) subtitleBottomPortrait.floatValue = it
                else subtitleBottomLandscape.floatValue = it
            },
            // 时差即时生效（时间轴查表偏移），同时落盘，切集/重进都还在
            onOffsetChange = {
                subtitleOffset = it
                settings.subtitleOffset = it
                saveState()
            },
            onOffsetReset = {
                subtitleOffset = 0f
                settings.subtitleOffset = 0f
                saveState()
            },
            // 颜色 / 描边 / 底衬：改一下就落盘，同时成为新片的默认值
            onColorChange = {
                subtitleColor = it
                settings.subtitleColor = it
                saveState()
            },
            onOutlineChange = {
                subtitleOutline = it
                settings.subtitleOutline = it
                saveState()
            },
            onBackgroundChange = {
                subtitleBackground = it
                settings.subtitleBackground = it
                saveState()
            },
            onToggleSubtitle = { open -> if (open) openSubtitle() else closeSubtitle() },
            onSelectEmbedded = { selectEmbedded(it) },
            onPickCandidate = { loadCandidate(it) },
            onPickCustom = { entry ->
                scope.launch { applyExternal(File(entry.path), entry.label, entry.path) }
            },
            onDeleteCustom = { deleteCustomSubtitle(it) },
            // 选完不关卡片：返回时新字幕已经出现在「文件自带字幕」下面那一组里
            onPickFile = { subtitlePicker.launch(arrayOf("*/*")) },
            onToggleSecondary = { open -> if (open) openSecondary() else closeSecondary() },
            onPickSecondary = { loadSecondary(it) },
            onPickSecondaryCustom = { entry ->
                scope.launch { loadSecondaryFile(File(entry.path), entry.label, entry.path) }
            },
            onDeleteSecondaryCustom = { deleteCustomSubtitle(it) },
            onPickSecondaryFile = { secondaryPicker.launch(arrayOf("*/*")) },
            onRequestFileAccess = {
                fileAccessLauncher.launch(
                    StorageAccess.requestIntent(context, context.packageName)
                )
            },
            onDismiss = {
                showSubtitleSheet = false
                draggingSubtitle = null
            },
        )

        OptionPanel(
            visible = showSpeedSheet,
            placement = sheetPlacement,
            heightFraction = sheetHeight,
            title = tr("播放速度"),
            options = SPEEDS.map { "${trimSpeed(it)}x" },
            selectedIndex = SPEEDS.indexOfFirst { abs(it - speed) < 0.01f },
            // 8 个选项用正常行距会排到屏幕外，还得滑一下才看得全
            dense = true,
            onSelect = { i ->
                val chosen = SPEEDS[i]
                speed = chosen
                player.setPlaybackSpeed(chosen)
                settings.speed = chosen
                saveState()
                showSpeedSheet = false
            },
            onDismiss = { showSpeedSheet = false },
        )

        OptionPanel(
            visible = showAudioSheet,
            placement = sheetPlacement,
            heightFraction = sheetHeight,
            title = tr("音轨"),
            options = audioTracks.map { it.label },
            selectedIndex = audioTracks.indexOfFirst { it.selected },
            emptyHint = tr("这个视频没有可用的音轨"),
            onSelect = { i ->
                audioTracks.getOrNull(i)?.let { opt ->
                    audioLabel = opt.label
                    player.trackSelectionParameters =
                        player.trackSelectionParameters.buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                            .setOverrideForType(
                                TrackSelectionOverride(opt.group.mediaTrackGroup, opt.index)
                            )
                            .build()
                }
                // 记住这部片选了哪条音轨（label 优先，序号兜底）
                saveState()
                showAudioSheet = false
            },
            onDismiss = { showAudioSheet = false },
        )

        DiagnosticsPanel(
            visible = showDiagnostics,
            placement = diagnosticsPlacement,
            sections = remember(tracksVersion, showDiagnostics) {
                if (showDiagnostics) PlayerDiagnostics.build(activity, player) else emptyList()
            },
            onDismiss = { showDiagnostics = false },
        )
    }
}

// ------------------------------------------------------------------
// 组件
// ------------------------------------------------------------------

/**
 * 手势识别区要避开的边缘厚度。
 *
 * 取 `WindowInsets.systemGestures`（系统自己上报的全面屏手势热区）与刘海区里
 * 更大的那个，再各加一圈余量：
 *
 * - 左右：系统「返回上一级」的侧滑热区；
 * - 底部：「上滑回桌面 / 上滑切换任务」的热区；
 * - 顶部：下拉通知栏 / 控制中心。沉浸模式下部分 ROM 不上报顶部热区，
 *   所以额外给 [GESTURE_SAFE_TOP]。
 *
 * 用法是把这块 padding 加在**手势层**上（不是整个播放页）：识别区往里缩一圈，
 * 从边缘起手的事件根本进不到 `pointerInput`，不会被误判成快进 / 音量 / 亮度；
 * 而控制层按钮、字幕、视频画面仍然占满整屏。
 */
@Composable
private fun gestureSafePadding(): PaddingValues {
    val gestures = WindowInsets.systemGestures.asPaddingValues()
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    // 这里的 start/end 是"书写方向"的左/右；播放器不做 RTL 布局，
    // 直接用 Ltr 取值即可（Insets 自身已按布局方向解析过）。
    val ltr = LayoutDirection.Ltr
    return PaddingValues(
        start = maxOf(gestures.calculateLeftPadding(ltr), cutout.calculateLeftPadding(ltr)) +
            GESTURE_SAFE_SIDE,
        end = maxOf(gestures.calculateRightPadding(ltr), cutout.calculateRightPadding(ltr)) +
            GESTURE_SAFE_SIDE,
        top = maxOf(gestures.calculateTopPadding(), cutout.calculateTopPadding()) +
            GESTURE_SAFE_TOP,
        bottom = maxOf(gestures.calculateBottomPadding(), cutout.calculateBottomPadding()) +
            GESTURE_SAFE_BOTTOM,
    )
}

private sealed interface Indicator {
    data class Brightness(val value: Float) : Indicator
    data class Volume(val value: Float) : Indicator
    data class Seek(val seconds: Int) : Indicator
    data class PlayPause(val playing: Boolean) : Indicator
}

internal data class TrackOption(
    val group: Tracks.Group,
    val index: Int,
    val label: String,
    val selected: Boolean,
)

@Composable
private fun LockSideButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    dim: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.padding(horizontal = 4.dp),
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = Color.White.copy(alpha = if (dim) 0.5f else 0.9f),
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * 半透明的胶囊动作按钮（「从头播放」/「跳过片头」/「下一集」）。
 *
 * 直接画在半透明底上而不是套一个 Material Button：片尾时画面上往往是一片黑或一片白，
 * 半透明黑底 + 白字两边都能看清，也不抢视频画面的注意力。
 *
 * 两条状态：
 * - 出现 [ACTION_DIM_DELAY_MS] 毫秒后还没被点就淡下去（透明度 0.34）。按钮是"顺手的入口"，
 *   长时间亮着反而挡画面；淡掉之后仍然点得到。
 * - [onClose] 不为空时，右上角挂一个带圆圈的小「×」，点了让调用方把按钮收掉
 *   （「跳过片头」在整段片头里都会挂着，不想看这一集片头的人需要能关掉它）。
 *
 * [compact] 是「下一集」的样式：内边距更小、底色更浅 —— 它只在片尾出现，
 * 没必要占那么大一块。
 */
@Composable
private fun CenterActionButton(
    icon: ImageVector,
    label: String,
    compact: Boolean = false,
    onClose: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    // 8 秒后自动变淡。淡了不消失：用户可能正好在第 9 秒想按，不该为此再晃一下屏幕
    var dimmed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(ACTION_DIM_DELAY_MS)
        dimmed = true
    }
    val contentAlpha by animateFloatAsState(
        targetValue = if (dimmed) 0.34f else 1f,
        animationSpec = tween(700),
        label = "actionContentAlpha",
    )

    /*
     * 按下反馈：按下去缩 6%，松手弹回。
     *
     * 以前这个按钮 `indication = null`，按下去**一点反馈都没有** —— 手指已经按到了，
     * 却不知道有没有生效。缩放走弹簧（几乎不过冲），一按一松是一次"顿挫"，
     * 缩放只影响绘制，不占布局，所以按钮不会把旁边的「×」挤动。
     */
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = Motion.SpringSnappy,
        label = "actionPressScale",
    )

    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .alpha(contentAlpha)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .clip(RoundedCornerShape(28.dp))
                .background(Color.Black.copy(alpha = if (compact) 0.42f else 0.66f))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(
                    horizontal = if (compact) 14.dp else 22.dp,
                    vertical = if (compact) 9.dp else 12.dp,
                ),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(if (compact) 18.dp else 22.dp),
            )
            Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
            Text(
                label,
                color = Color.White,
                fontSize = if (compact) 13.sp else 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (onClose != null) {
            // 「×」不跟着变淡：它就是用来关掉一个已经烦人的按钮的，不该一起糊掉
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 7.dp, y = (-7).dp)
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.78f))
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = tr("关闭"),
                    tint = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(11.dp),
                )
            }
        }
    }
}

/**
 * 带标记点的进度条。
 *
 * 不自己重画一整套 Slider，是因为现有的拖动 / 防抖 / 端点行为都调过很多轮了；
 * 这里只是在 Material3 的 Slider 上叠一层 `drawWithContent`，把片头起止和片尾起点
 * 画成小白点。横向位置要跟轨道对齐：M3 的轨道两端各内缩半个滑块（2dp），
 * 不扣掉这一点，越靠近两端的点偏得越明显。
 */
@Composable
private fun MarkedSlider(
    value: Float,
    markers: List<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = Color.White.copy(alpha = 0.25f),
        ),
        modifier = modifier.drawWithContent {
            drawContent()
            if (markers.isEmpty()) return@drawWithContent
            val inset = 2.dp.toPx()
            val track = size.width - inset * 2
            if (track <= 0f) return@drawWithContent
            markers.forEach { fraction ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.92f),
                    radius = 2.5.dp.toPx(),
                    center = Offset(
                        x = inset + track * fraction.coerceIn(0f, 1f),
                        y = size.height / 2f,
                    ),
                )
            }
        },
    )
}

/** 图标按钮：不画底、不带文字，靠 tint 表示激活态。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeatureButton(
    icon: ImageVector,
    description: String,
    active: Boolean = false,
    size: Dp = 42.dp,
    // 图标占按钮边长的比例。Material 图标的内边距不一样（PlaylistPlay 的线条偏细、
    // 留白偏大，看着明显比 Speed / Subtitles 小一号），所以单独给需要"补视觉重量"的按钮调
    iconScale: Float = 0.5f,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val tint = if (active) MaterialTheme.colorScheme.primary else Color.White
    /*
     * 按下反馈：按下去缩 12%，松手弹回。
     *
     * 这里原来用 `detectTapGestures`，按下去**完全没有反馈**（连水波纹都没有），
     * 手指按到了却不知道生效没有。换成 `combinedClickable` 之后既能拿到按下状态，
     * 长按（解除方向锁定）也照旧 —— 它内部同样用 rememberUpdatedState 包了 lambda，
     * 不会因为重组把长按打断。
     */
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = Motion.SpringSnappy,
        label = "featurePressScale",
    )
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                // 不画水波纹：播放器叠在画面上，扩散的圆环会盖住视频内容，
                // 缩放本身已经把"按到了"说清楚了
                indication = null,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint,
            // 42dp → 21dp，窄屏缩到 36dp 时图标同步缩，不至于挤满整块
            modifier = Modifier.size(size * iconScale),
        )
    }
}

@Composable
private fun IndicatorOverlay(indicator: Indicator, modifier: Modifier = Modifier) {
    Surface(
        color = Color.Black.copy(alpha = 0.68f),
        shape = RoundedCornerShape(30.dp),
        modifier = modifier,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (indicator) {
                is Indicator.Brightness -> {
                    Icon(
                        Icons.Rounded.Brightness6,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    LevelBar(indicator.value)
                }

                is Indicator.Volume -> {
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    LevelBar(indicator.value)
                }

                is Indicator.Seek -> {
                    Icon(
                        if (indicator.seconds < 0) Icons.Rounded.FastRewind
                        else Icons.Rounded.FastForward,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        tr("%d 秒").format(abs(indicator.seconds)),
                        color = Color.White,
                        fontSize = 13.sp,
                    )
                }

                is Indicator.PlayPause -> {
                    Icon(
                        if (indicator.playing) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (indicator.playing) tr("播放") else tr("暂停"),
                        color = Color.White,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun LevelBar(value: Float) {
    ThinProgressBar(
        progress = value,
        modifier = Modifier.width(110.dp),
        height = 3.dp,
        color = Color.White,
        trackColor = Color.White.copy(alpha = 0.25f),
    )
}

// ------------------------------------------------------------------
// 工具
// ------------------------------------------------------------------

/**
 * 待还原的轨道选择（内嵌字幕 / 音轨）。
 *
 * 用普通字段而不是 Compose 状态：它只被"取一次就扔"，不需要触发重组。
 * 反过来，如果把它放进副作用 key，在副作用内部置空会导致协程被取消重启，
 * 后半段（音轨）就丢了。
 */
private class PendingTracks {
    var text: Pair<String?, Int>? = null
    var audio: Pair<String?, Int>? = null

    /**
     * 上次是"关闭字幕"。
     *
     * 必须显式禁用文本轨：播放器对新片子会按默认选择挑一条内嵌字幕，
     * 不写这一步的话，"上次关掉了字幕"永远还原不回来。
     */
    var textOff: Boolean = false

    /**
     * 主动打开这部片、又没有同目录外挂字幕：等轨道加载完挑一条**文件自带**的字幕轨。
     *
     * 优先中文（中英双语的片子默认挂上去的常常是英文，看起来像"字幕没生效"），
     * 没有中文就挑第一条 —— 宁可挂英文字幕，也不要"明明有字幕却显示关闭"。
     */
    var autoEmbedded: Boolean = false
}

/** 内嵌轨道 label 看着像中文吗（`中文` / `简中` / `chs` / `zh-Hans` 都算）。 */
private fun isChineseTrackLabel(label: String): Boolean {
    val l = label.lowercase()
    return l.contains("中文") || l.contains("简体") || l.contains("繁体") || l.contains("繁體") ||
        l.contains("简中") || l.contains("繁中") || l.contains("中字") || l.contains("chinese") ||
        l.contains("chs") || l.contains("cht") || l.contains("chi") || l.contains("zho") ||
        l.contains("zh-") || l == "zh" || l.startsWith("zh ")
}

/**
 * 在同类轨道里按记录找到对应的那一条。
 * 先认 label（重新封装后轨道序号会变），再用序号兜底，都不行返回 -1。
 */
private fun matchTrack(options: List<TrackOption>, label: String?, index: Int): Int {
    if (label != null) {
        val byLabel = options.indexOfFirst { it.label == label }
        if (byLabel >= 0) return byLabel
    }
    return if (index in options.indices) index else -1
}

/**
 * 按记录还原外挂字幕。
 *
 * 三级兜底：候选列表里按文件名认 → 按绝对路径认 → 直接读记录的路径。
 * 最后一步是给"没给所有文件访问权限"留的活口 ——
 * 那时 [SubtitleFinder] 拿不到目录列表，但文件本身还在。
 */
private fun resolveSubtitle(
    candidates: List<SubtitleCandidate>,
    label: String?,
    path: String?,
): SubtitleCandidate? {
    if (label != null) candidates.firstOrNull { it.label == label }?.let { return it }
    if (path != null) candidates.firstOrNull { it.file.absolutePath == path }?.let { return it }
    return path?.let { File(it) }?.takeIf { it.isFile && it.length() > 0 }
        ?.let { SubtitleCandidate(it, 1f) }
}

private fun collectTracks(player: Player, type: Int): List<TrackOption> =
    collectTracks(player.currentTracks, type)

private fun collectTracks(tracks: Tracks, type: Int): List<TrackOption> {
    val out = mutableListOf<TrackOption>()
    tracks.groups.forEach { group ->
        if (group.type == type) {
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                out += TrackOption(
                    group = group,
                    index = i,
                    label = format.label
                        ?: format.language?.uppercase()
                        ?: I18n.t("轨道 %d").format(out.size + 1),
                    selected = group.isTrackSelected(i),
                )
            }
        }
    }
    return out
}

/**
 * 带外挂字幕的 MediaItem —— **只给 TTML / DFXP 这类自解析不了的格式兜底用**。
 *
 * 普通字幕（SRT / ASS / VTT）一律自绘，不走这里：重建 MediaItem 会重新打开视频流，
 * 用户看到的就是"点一下字幕，画面卡一下"。
 *
 * 顺带把 mediaId / 标题也带上 —— mediaId 为空时通知栏和锁屏的片名会变成空白
 * （媒体会话只认当前 mediaItem 的 metadata）。
 */
private fun mediaItemWithSubtitle(
    videoUri: Uri,
    title: String,
    subtitleUri: Uri,
    subtitleMime: String,
    subtitleLabel: String?,
): MediaItem = MediaItem.Builder()
    .setUri(videoUri)
    .setMediaId(title)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .build()
    )
    .setSubtitleConfigurations(
        listOf(
            MediaItem.SubtitleConfiguration.Builder(subtitleUri)
                .setMimeType(subtitleMime)
                .setLanguage("zh")
                .setLabel(subtitleLabel)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
        )
    )
    .build()

/** 兜底换字幕：ExoPlayer 不支持运行时追加外挂字幕，只能重建 MediaItem。 */
private fun rebuild(
    player: Player,
    videoUri: Uri,
    title: String,
    subtitleUri: Uri,
    subtitleMime: String,
    subtitleLabel: String?,
    speed: Float,
) {
    val resumeAt = player.currentPosition
    val wasPlaying = player.isPlaying

    // "关闭字幕"会把文本轨整个禁掉，这个开关是 player 级的 ——
    // 换字幕必须放开，否则新挂的外挂字幕不显示
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        .build()

    player.setMediaItem(
        mediaItemWithSubtitle(videoUri, title, subtitleUri, subtitleMime, subtitleLabel),
        resumeAt,
    )
    player.prepare()
    player.playWhenReady = wasPlaying
    player.setPlaybackSpeed(speed)
}

/**
 * 结尾保护：永远不要 seek 到正好等于 duration。
 *
 * 部分 MKV 的"时长"比最后一个可定位帧略靠后，seek 到端点会让 ExoPlayer 直接进
 * ERROR 状态（`READ_POSITION_OUT_OF_RANGE` 一类），之后所有操作都无效 ——
 * 用户看到的就是"双击快进报错、画面卡死"。留 1 秒余量，肉眼无差别。
 *
 * 夹取逻辑在 [PlayerScreen] 内部的 clampSeek 里（要多带一份"实测片尾"），
 * 这里只留常量给两处共用。
 */
private const val SEEK_END_GUARD_MS = 1_000L

/**
 * seek 之后进度条"钉在目标点"的容差与超时。
 *
 * 播放器报的位置和目标差在 0.8 秒以内就算到了（关键帧对齐会让它有一点偏差）；
 * 超过 3 秒还没追上（seek 失败 / 目标被夹到片尾）就认命，交还给真实位置。
 */
private const val SEEK_HOLD_TOLERANCE_MS = 800L
private const val SEEK_HOLD_TIMEOUT_MS = 3_000L

private fun persistProgress(
    scope: CoroutineScope,
    store: ProgressStore,
    player: Player,
    target: PlayTarget,
) {
    val pos = player.currentPosition
    val dur = player.duration.let { if (it > 0) it else 0L }
    scope.launch { store.save(target.uri.toString(), target.title, pos, dur) }
}

private fun applyBrightness(window: android.view.Window, value: Float) {
    window.attributes = window.attributes.apply {
        screenBrightness = value.coerceIn(0.02f, 1f)
    }
}

private fun applyVolume(audioManager: AudioManager, value: Float) {
    val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (max <= 0) return
    val index = (value.coerceIn(0f, 1f) * max).toInt()
    runCatching {
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, index, 0)
    }
}

private fun rotateAndLock(activity: Activity) {
    val landscape =
        activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    // 用固定的 LANDSCAPE / PORTRAIT 而不是 SENSOR_*，这样转过去之后不再跟随手机
    activity.requestedOrientation =
        if (landscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        else ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
}

/**
 * 画中画参数：把播放/暂停做成 RemoteAction 交给系统绘制。
 * 小窗口里自绘按钮缩到 1/4 后基本点不中，这是 PiP 控件"失灵"的根因。
 */
private fun buildPipParams(
    activity: Activity,
    isPlaying: Boolean,
    videoWidth: Int,
    videoHeight: Int,
): PictureInPictureParams {
    val label = if (isPlaying) I18n.t("暂停") else I18n.t("播放")
    val action = android.app.RemoteAction(
        Icon.createWithResource(activity, if (isPlaying) R.drawable.ic_pip_pause else R.drawable.ic_pip_play),
        label,
        label,
        PendingIntent.getBroadcast(
            activity,
            REQ_PIP_TOGGLE,
            Intent(activity, PipActionReceiver::class.java)
                .setAction(PipActionReceiver.ACTION_TOGGLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ),
    )

    val builder = PictureInPictureParams.Builder().setActions(listOf(action))
    if (videoWidth > 0 && videoHeight > 0) {
        val ratio = videoWidth.toFloat() / videoHeight
        // 系统只接受 1:2.39 ~ 2.39:1 之间的宽高比
        if (ratio in 0.42f..2.39f) {
            runCatching { builder.setAspectRatio(Rational(videoWidth, videoHeight)) }
        }
    }
    return builder.build()
}

private const val REQ_PIP_TOGGLE = 41

private fun trimSpeed(value: Float): String =
    if (value == value.toInt().toFloat()) value.toInt().toString()
    else value.toString().trimEnd('0').trimEnd('.')

private fun Context.findActivity(): Activity {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    throw IllegalStateException("PlayerScreen 必须运行在 Activity 中")
}
