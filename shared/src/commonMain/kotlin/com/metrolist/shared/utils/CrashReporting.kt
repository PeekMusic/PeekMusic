package com.metrolist.shared.utils

import com.metrolist.shared.BuildConfig
import com.metrolist.shared.peek.PeekFork

/**
 * Nightlies and builds without a `SENTRY_DSN`, such as forks, never initialize Sentry or offer crash reporting.
 *
 * PeekMusic: PeekFork.CRASH_REPORTING_AVAILABLE keeps it off even if a DSN is set by accident.
 */
fun isCrashReportingAvailable(): Boolean =
    PeekFork.CRASH_REPORTING_AVAILABLE && BuildConfig.SENTRY_DSN.isNotEmpty() && '+' !in BuildConfig.APP_VERSION
