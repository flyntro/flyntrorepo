package com.flyntro.app.data

/** Against fake accounts. The same list of throwaway email services is in index.html (TEMP_MAIL) and firestore.rules. */
object Accounts {
    private val TEMP_MAIL = Regex("@([a-z0-9-]+\\.)*(mailinator\\.com|guerrillamail\\.com|guerrillamail\\.net|guerrillamail\\.org|guerrillamailblock\\.com|sharklasers\\.com|grr\\.la|10minutemail\\.com|10minutemail\\.net|temp-mail\\.org|temp-mail\\.io|tempmail\\.com|tempmail\\.net|tempmail\\.dev|tempmailo\\.com|tmpmail\\.org|tmpmail\\.net|throwawaymail\\.com|yopmail\\.com|yopmail\\.net|yopmail\\.fr|getnada\\.com|nada\\.email|trashmail\\.com|trashmail\\.de|dispostable\\.com|maildrop\\.cc|mailnesia\\.com|mohmal\\.com|emailondeck\\.com|fakeinbox\\.com|tempail\\.com|mintemail\\.com|mailcatch\\.com|spamgourmet\\.com|1secmail\\.com|1secmail\\.org|1secmail\\.net|minuteinbox\\.com|burnermail\\.io|moakt\\.com|tempr\\.email|discard\\.email|mail\\.tm|inboxkitten\\.com|emailfake\\.com|crazymailing\\.com|mytemp\\.email|dropmail\\.me|tempinbox\\.com|spambox\\.us|getairmail\\.com|mailpoof\\.com|tempmailaddress\\.com|fakemail\\.net|emailtemporanea\\.com|luxusmail\\.org|internxt\\.com|byom\\.de|mail7\\.io|33mail\\.com|anonaddy\\.me|mailsac\\.com)$", RegexOption.IGNORE_CASE)
    fun tempMail(email: String) = TEMP_MAIL.containsMatchIn(email.trim())
}
