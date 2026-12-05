package com.example.zbcardemo.utils.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * 时间管理工具。基于 java.time（minSdk 34 原生可用），线程安全。
 * 覆盖格式化、解析、友好相对时间、充电桩"当前使用情况"更新时间等场景。
 */
object TimeUtils {

    const val PATTERN_DATE = "yyyy-MM-dd"
    const val PATTERN_TIME = "HH:mm:ss"
    const val PATTERN_DATE_TIME = "yyyy-MM-dd HH:mm:ss"
    const val PATTERN_COMPACT = "yyyyMMddHHmmss"

    private val zone: ZoneId get() = ZoneId.systemDefault()

    // ===== 格式化 =====

    /** 时间戳(毫秒) 按自定义 pattern 格式化 */
    fun format(millis: Long, pattern: String = PATTERN_DATE_TIME): String {
        val formatter = DateTimeFormatter.ofPattern(pattern)
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone).format(formatter)
    }

    fun formatDate(millis: Long): String = format(millis, PATTERN_DATE)
    fun formatTime(millis: Long): String = format(millis, PATTERN_TIME)
    fun formatDateTime(millis: Long): String = format(millis, PATTERN_DATE_TIME)

    /** LocalDateTime 格式化 */
    fun format(dateTime: LocalDateTime, pattern: String = PATTERN_DATE_TIME): String =
        dateTime.format(DateTimeFormatter.ofPattern(pattern))

    // ===== 解析 =====

    /** 字符串转时间戳(毫秒) */
    fun parseToMillis(text: String, pattern: String = PATTERN_DATE_TIME): Long {
        val formatter = DateTimeFormatter.ofPattern(pattern)
        return LocalDateTime.parse(text, formatter).atZone(zone).toInstant().toEpochMilli()
    }

    fun nowMillis(): Long = System.currentTimeMillis()
    fun nowDateTime(): LocalDateTime = LocalDateTime.now(zone)

    // ===== 相对 / 友好时间 =====

    /**
     * 相对当前时间的友好描述：刚刚 / x分钟前 / x小时前 / x天前，超过一周显示日期。
     * 用于充电桩"更新于 xx 分钟前"这类展示。
     */
    fun friendlyTimeAgo(timestampMillis: Long, now: Long = nowMillis()): String {
        val diff = now - timestampMillis
        if (diff < 0) return format(timestampMillis, PATTERN_DATE_TIME)
        val minute = TimeUnit.MINUTES.convert(diff, TimeUnit.MILLISECONDS)
        val hour = TimeUnit.HOURS.convert(diff, TimeUnit.MILLISECONDS)
        val day = TimeUnit.DAYS.convert(diff, TimeUnit.MILLISECONDS)
        return when {
            diff < TimeUnit.MINUTES.toMillis(1) -> "刚刚"
            minute < 60 -> "${minute}分钟前"
            hour < 24 -> "${hour}小时前"
            day < 7 -> "${day}天前"
            else -> format(timestampMillis, PATTERN_DATE)
        }
    }

    // ===== 判断 =====

    fun isToday(millis: Long): Boolean =
        LocalDate.ofInstant(Instant.ofEpochMilli(millis), zone) == LocalDate.now(zone)

    fun isSameDay(millisA: Long, millisB: Long): Boolean =
        LocalDate.ofInstant(Instant.ofEpochMilli(millisA), zone) ==
            LocalDate.ofInstant(Instant.ofEpochMilli(millisB), zone)

    /** 指定毫秒是否晚于给定时间 */
    fun isInFuture(millis: Long, now: Long = nowMillis()): Boolean = millis > now

    // ===== 时长格式化 =====

    /**
     * 秒 -> "HH:mm:ss" 或 "x小时y分钟"，用于充电时长展示。
     */
    fun formatDuration(totalSeconds: Long, humanReadable: Boolean = true): String {
        if (totalSeconds < 0) return "00:00:00"
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return if (humanReadable) {
            when {
                h > 0 -> "${h}小时${m}分钟"
                m > 0 -> "${m}分钟${s}秒"
                else -> "${s}秒"
            }
        } else {
            "%02d:%02d:%02d".format(h, m, s)
        }
    }

    /** 两个时间戳相差的自然日天数 */
    fun daysBetween(millisA: Long, millisB: Long): Long {
        val a = LocalDate.ofInstant(Instant.ofEpochMilli(millisA), zone)
        val b = LocalDate.ofInstant(Instant.ofEpochMilli(millisB), zone)
        return ChronoUnit.DAYS.between(a, b)
    }

    /** 当日结束(23:59:59.999) 的时间戳 */
    fun endOfDayMillis(millis: Long = nowMillis()): Long {
        val start = LocalDate.ofInstant(Instant.ofEpochMilli(millis), zone).atStartOfDay()
        return start.plusDays(1).minusNanos(1_000_000).atZone(zone).toInstant().toEpochMilli()
    }
}
