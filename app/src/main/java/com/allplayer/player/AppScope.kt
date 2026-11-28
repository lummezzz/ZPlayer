package com.allplayer.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 应用级协程作用域。
 *
 * 用途：播放页被移除时（onDispose）还要把续播进度写进数据库，
 * 而 rememberCoroutineScope 在那一刻已经被取消，写不进去。
 */
object AppScope {
    val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
