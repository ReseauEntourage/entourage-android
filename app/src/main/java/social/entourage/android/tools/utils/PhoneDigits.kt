package social.entourage.android.tools.utils

/**
 * Remplace tout chiffre Unicode (arabe-indien ٠-٩, persan ۰-۹, etc.) par son équivalent 0-9.
 *
 * Un téléphone réglé en arabe saisit les chiffres arabes-indiens : « ٠٦… » n'était pas reconnu
 * comme un numéro commençant par 0, et le serveur refusait le numéro (INVALID_PHONE_FORMAT).
 */
fun String.toAsciiDigits(): String = buildString(length) {
    for (c in this@toAsciiDigits) {
        val digit = if (Character.isDigit(c)) Character.digit(c, 10) else -1
        append(if (digit in 0..9) ('0' + digit) else c)
    }
}
