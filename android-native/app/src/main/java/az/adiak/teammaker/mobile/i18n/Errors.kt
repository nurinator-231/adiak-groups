package az.adiak.teammaker.mobile.i18n

import az.adiak.teammaker.mobile.data.ApiException

/**
 * Server RPC errors are English sentences; reuse the AZ dictionary when it has the sentence
 * (the web client does the same through `trErr`).
 */
internal fun translateServerMessage(msg: String): String? {
    if (msg.isBlank()) return null
    return if (I18n.lang == Lang.En) msg else msg.takeIf { I18n.known(it) }
}

internal fun errorText(e: Throwable): String = when (e) {
    is ApiException -> when {
        e.isNetwork -> I18n.t("No connection to the server. Check your internet.")
        e.isAuth -> I18n.t("Wrong ID or password")
        else -> translateServerMessage(e.rawMessage) ?: I18n.t("Something went wrong. Please try again.")
    }
    else -> translateServerMessage(e.message.orEmpty()) ?: I18n.t("Something went wrong. Please try again.")
}
