package az.adiak.teammaker.mobile.data

import android.content.Context
import az.adiak.teammaker.mobile.BuildConfig

/** Manual dependency container: three objects, no DI framework needed. */
class AppContainer(context: Context) {
    val store = SessionStore(context)
    val api = SupabaseApi(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_KEY, store)
    val repo = AdiakRepository(api, store)
}
