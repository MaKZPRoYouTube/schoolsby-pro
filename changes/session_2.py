from pathlib import Path

A = "app/src/main/java/by/schoolbypro/data/"


def sub(path, old, new):
    p = Path(path)
    s = p.read_text()
    assert s.count(old) == 1, (path, old, s.count(old))
    p.write_text(s.replace(old, new))


J = A + "network/PersistentCookieJar.kt"
sub(J, """    fun clear() {
        cookieStore.clear()
        lastPersistedSnapshot = null
        sessionStorage.clearSession()
""", """    fun clear() {
        sessionStorage.clearSession()
        expire()
    }

    /** Forgets cookies only; unlike [clear] it leaves the stored account untouched. */
    fun expire() {
        cookieStore.clear()
        lastPersistedSnapshot = null
""")

sub(A + "repository/SchoolsByRepository.kt", """        cookieJar.clear()
        sessionStorage.expireSession()
""", """        cookieJar.expire()
        sessionStorage.expireSession()
""")
