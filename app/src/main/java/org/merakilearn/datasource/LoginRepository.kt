package org.merakilearn.datasource

import android.app.Application
import androidx.preference.PreferenceManager
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.merakilearn.core.utils.CorePreferences
import org.merakilearn.datasource.network.SaralApi
import org.merakilearn.datasource.network.model.LoginRequest
import org.merakilearn.datasource.network.model.LoginResponse
import org.merakilearn.datasource.network.model.ResidentialProgramPathwayResponse
import org.navgurukul.learn.courses.db.CoursesDatabase

class LoginRepository(
    private val applicationApi: SaralApi,
    private val application: Application,
    private val courseDb: CoursesDatabase,
    private val userRepo: UserRepo,
    private val corePreferences: CorePreferences,
//    private val authenticationRepository: AuthenticationRepository
) {
    suspend fun loginWithAuthToken(authToken: String?): LoginResponse? {
        return try {
//            val isFakeLogin = userRepo.isFakeLogin()
//            val id = if (isFakeLogin) {
//                userRepo.getFakeLoginResponseId()
//            } else {
//                null
//            }
//            val loginRequest = LoginRequest(authToken, id = id, language = corePreferences.selectedLanguage)
            // The server turns the whole sign-in down for a language it does not list.
            val lang = corePreferences.selectedLanguage.lowercase().takeIf { it in setOf("hi", "en", "te", "ta") } ?: "en"
            val loginRequest = LoginRequest(authToken, language = lang)
            val response = applicationApi.initLoginAsync(loginRequest)
//            if (isFakeLogin) {
//                userRepo.resetFakeLogin()
//            }
            userRepo.saveUserLoginResponse(response)
            response
        } catch (ex: Exception) {
            // The server's own refusal (an HTTP error) is told apart from no network or an answer the app
            // could not read, so the learner is not told their email is taken when it is not.
            lastSignInRefused = ex is retrofit2.HttpException
            FirebaseCrashlytics.getInstance().log("sign-in failed: " + ((ex as? retrofit2.HttpException)?.let { "HTTP ${it.code()}" } ?: ex.javaClass.simpleName))
            FirebaseCrashlytics.getInstance().recordException(ex)
            null
        }
    }

    /** True when the last sign-in was turned down by the server itself. */
    @Volatile var lastSignInRefused = false
        private set

//    suspend fun performFakeSignUp(): LoginResponse? {
//        return try {
//            val loginRequest =
//                LoginRequest(null, language = corePreferences.selectedLanguage)
//            val response = applicationApi.initFakeSignUpAsync(loginRequest)
//            userRepo.saveFakeLoginResponse(response)
//            response
//        } catch (ex: Exception) {
//            FirebaseCrashlytics.getInstance().recordException(ex)
//            null
//        }
//    }

    suspend fun getPathwayForResidentialProgram(): ResidentialProgramPathwayResponse? {
        return try {
            val response = applicationApi.getResidentialProgramPathway()
            response
        } catch (ex: Exception) {
            FirebaseCrashlytics.getInstance().recordException(ex)
            null
        }
    }

    suspend fun logOut(): Boolean {
        return try {
            withContext(Dispatchers.IO) {
                courseDb.clearAllTables()
                PreferenceManager.getDefaultSharedPreferences(application).edit().clear().apply()
//                authenticationRepository.logout()
                return@withContext true
            }
        } catch (ex: Exception) {
            FirebaseCrashlytics.getInstance().recordException(ex)
            false
        }
    }
}