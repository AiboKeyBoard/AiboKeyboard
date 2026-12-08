package com.aibokey.keyboard.translation

import android.content.Context
import com.aibokey.keyboard.R

fun Context.translationErrorMessage(error: TranslationError): String = when (error) {
    TranslationError.Offline -> getString(R.string.err_offline)
    TranslationError.MeteredBlocked -> getString(R.string.err_metered_blocked)
    TranslationError.Timeout -> getString(R.string.err_timeout)
    TranslationError.SameLanguage -> getString(R.string.err_same_language)
    TranslationError.Empty -> getString(R.string.err_empty)
    is TranslationError.TooLong -> getString(R.string.err_too_long, error.maxChars)
    is TranslationError.UnsupportedPair -> getString(R.string.err_unsupported_pair)
    is TranslationError.RateLimited -> getString(R.string.err_rate_limited)
    TranslationError.ServiceUnavailable -> getString(R.string.err_service_unavailable)
    TranslationError.NotConfigured -> getString(R.string.err_not_configured)
    TranslationError.Rejected -> getString(R.string.err_rejected)
    TranslationError.BadResponse -> getString(R.string.err_bad_response)
    TranslationError.Unauthenticated -> getString(R.string.err_unauthenticated)
    TranslationError.QuotaExceeded -> getString(R.string.err_quota_exceeded)
    TranslationError.FeatureRequiresPlus -> getString(R.string.err_feature_requires_plus)
    is TranslationError.Unknown -> getString(R.string.err_unknown)
}
