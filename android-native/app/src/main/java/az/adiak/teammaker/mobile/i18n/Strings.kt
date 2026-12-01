package az.adiak.teammaker.mobile.i18n

/*
 * AZ / EN strings.
 *
 * Keys are the English source strings used by the web client
 * (assets/js/shared/i18n.js AZ map), so both clients always say the same thing.
 * Only the keys the native screens use today are copied; add more by taking the
 * value straight from i18n.js instead of inventing a translation.
 */

enum class Lang(val code: String) {
    Az("az"),
    En("en"),
}

object I18n {

    @Volatile
    var lang: Lang = Lang.Az

    fun t(key: String, vararg args: Pair<String, String>): String {
        var out = if (lang == Lang.Az) Az[key] ?: key else key
        for ((name, value) in args) out = out.replace("{" + name + "}", value)
        return out
    }

    /** True when the AZ map already has this exact source string. */
    fun known(key: String): Boolean = Az.containsKey(key)
}

private val Az: Map<String, String> = mapOf(
        "Log in" to "Daxil ol",
        "Type your ID" to "ID-nizi yazın",
        "Password" to "Parol",
        "Your ID (for example ali.m)" to "ID-niz (məsələn, ali.m)",
        "Wrong ID or password" to "ID və ya parol yanlışdır",
        "No connection to the server. Check your internet." to "Serverlə əlaqə yoxdur. İnternetinizi yoxlayın.",
        "Connection problem. Please try again." to "Bağlantı problemi. Yenidən cəhd edin.",
        "Connection problem. Retrying…" to "Bağlantı problemi. Yenidən cəhd edilir…",
        "Set a new password" to "Yeni parol təyin edin",
        "New password (min 6)" to "Yeni parol (ən azı 6 simvol)",
        "Save and continue" to "Yadda saxla və davam et",
        "Passwords do not match" to "Parollar uyğun gəlmir",
        "At least 6 characters" to "Ən azı 6 simvol",
        "Choose your class" to "Sinfinizi seçin",
        "Class" to "Sinif",
        "Continue" to "Davam et",
        "No classes have been created yet. Ask your class representative or an admin." to "Hələ sinif yaradılmayıb. Starostanızdan və ya adminə müraciət edin.",
        "That class group does not exist" to "Belə sinif yoxdur",
        "Home" to "Ana səhifə",
        "Welcome, {name}" to "Xoş gəlmisiniz, {name}",
        "Points" to "Xal",
        "Class rank" to "Sinifdə yer",
        "Avg points" to "Orta xal",
        "Group" to "Qrup",
        "You're in {g}" to "Siz {g} qrupundasınız",
        "You're idle" to "Qrupsuzsunuz",
        "Open a group and send a join request, create your own, or wait for an invitation." to "Bir qrupu açıb qoşulma müraciəti göndərin, öz qrupunuzu yaradın və ya dəvət gözləyin.",
        "you are the host" to "qrup rəhbəri sizsiniz",
        "{a}/{b} members" to "{a}/{b} üzv",
        "Medals" to "Medallar",
        "Tags" to "Taglar",
        "Class podium" to "Sinif podiumu",
        "Leaders" to "Liderlər",
        "No points yet" to "Hələ xal yoxdur",
        "Notifications" to "Bildirişlər",
        "Log out" to "Çıxış",
        "Are you sure you want to log out?" to "Çıxış etmək istədiyinizə əminsiniz?",
        "Cancel" to "Ləğv et",
        "Back" to "Geri",
        "Groups" to "Qruplar",
        "Search groups or members…" to "Qrup və ya üzv axtar…",
        "Free spots" to "Boş yeri olanlar",
        "No groups match" to "Uyğun qrup tapılmadı",
        "New group" to "Yeni qrup",
        "Create" to "Yarat",
        "Group name" to "Qrup adı",
        "Max members" to "Maksimum üzv sayı",
        "You become the host." to "Qrupun rəhbəri siz olacaqsınız.",
        "The group limit ({n}) is reached" to "Qrup limitinə ({n}) çatılıb",
        "Only idle students can create a group. Leave your group first." to "Yalnız qrupsuz tələbələr qrup yarada bilər. Əvvəlcə qrupunuzdan çıxın.",
        "Group full" to "Qrup doludur",
        "Put to vote" to "Səsverməyə qoy",
        "Leave group" to "Qrupdan çıx",
        "Are you sure you want to leave this group?" to "Bu qrupdan çıxmaq istədiyinizə əminsiniz?",
        "No groups yet. Create the first one!" to "Hələ qrup yoxdur. İlk qrupu siz yaradın!",
        "No members yet" to "Hələ üzv yoxdur",
        "host" to "host",
        "idle" to "qrupsuz",
        "You" to "Siz",
        "{n} free" to "{n} boş yer",
        "Light" to "Açıq",
        "Dark" to "Tünd",
        "Toggle theme" to "Mövzunu dəyiş",
        "You were signed out because this account was opened on another device." to "Bu hesaba başqa cihazdan daxil olunduğu üçün sessiyanız bağlandı.",
        "Switch class" to "Sinfi dəyiş",
        "Choose a class" to "Sinif seçin",
        "Choose the class you want to open." to "Açmaq istədiyiniz sinfi seçin.",
        "Something went wrong. Please try again." to "Nəsə səhv getdi. Yenidən cəhd edin.",
        "Profile" to "Profil",
        "Display name" to "Görünən ad",
        "Save" to "Yadda saxla",
        "Name saved" to "Ad yadda saxlanıldı",
        "Change password" to "Parolu dəyiş",
        "Top points" to "Ən çox xal",
        "Class ranking" to "Sinif reytinqi",
        "{n} participants · {f} free spots" to "{n} iştirakçı · {f} boş yer",
        "Join request" to "Qoşulma müraciəti",
        "You left the group" to "Qrupdan çıxdınız",
        "Password changed ✓" to "Parol dəyişdirildi ✓",
        "New password" to "Yeni parol",
        "Type your class group number" to "Akademik qrup nömrənizi yazın",
        "Build your presentation team" to "Təqdimat komandanı qur",
        "Earn your first point" to "İlk xalını qazan",
        "Leave your group first" to "Əvvəlcə qrupunuzdan çıxın",
        "my group" to "mənim qrupum",
        "Pick the class you study in. You can set it only once; an admin can change it later." to "Oxuduğunuz sinfi seçin. Bunu yalnız bir dəfə seçə bilərsiniz; sonra yalnız admin dəyişə bilər.",
        "Tap a member to see their profile" to "Profilə baxmaq üçün üzvə toxunun",
        "You are offline. Changes will not be saved." to "İnternet yoxdur. Dəyişikliklər saxlanmayacaq.",
        "Your temporary password stops working after this." to "Müvəqqəti parolunuz bundan sonra işləməyəcək.",
        "No tags yet" to "Hələ tag yoxdur",
)
