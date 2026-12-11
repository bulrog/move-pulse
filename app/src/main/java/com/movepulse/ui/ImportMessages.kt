package com.movepulse.ui

import android.content.Context
import com.movepulse.R
import com.movepulse.domain.Importer

/** The message of an import problem in the language of the app. */
fun importMessage(context: Context, e: Importer.ImportException): String = when (e.problem) {
    Importer.Problem.NOT_MOVEPULSE -> context.getString(R.string.imp_not_movepulse)
    Importer.Problem.UNSUPPORTED_VERSION -> context.getString(R.string.imp_unsupported, e.detail)
    Importer.Problem.UNKNOWN_MODE -> context.getString(R.string.imp_unknown_mode, e.detail)
    Importer.Problem.NOT_VALID -> context.getString(R.string.imp_not_valid, e.detail)
    Importer.Problem.BAD_DATE -> context.getString(R.string.imp_bad_date, e.detail)
    Importer.Problem.BAD_VALUE -> context.getString(R.string.imp_bad_value, e.detail)
    Importer.Problem.UNREADABLE -> context.getString(R.string.imp_unreadable)
}
