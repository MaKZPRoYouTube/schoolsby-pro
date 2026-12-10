package by.schoolbypro.data.model

data class LoginResult(
    val subdomain: String,
    val pupilId: String,
    val pupilName: String?,
    val schoolName: String?,
    val className: String? = null
)

data class PupilProfile(
    val pupilName: String?,
    val schoolName: String?,
    val className: String?
)

data class NewsItem(
    val id: String,
    val title: String,
    val date: String?,
    val snippet: String,
    val url: String?
)

data class MessageDialog(
    val id: String,
    val author: String,
    val preview: String,
    val timestamp: String?,
    val isUnread: Boolean
)

data class TermMarkItem(
    val subject: String,
    val quarter1: String? = null,
    val quarter2: String? = null,
    val quarter3: String? = null,
    val quarter4: String? = null,
    val yearMark: String? = null,
    val examMark: String? = null,
    val finalMark: String? = null
)
