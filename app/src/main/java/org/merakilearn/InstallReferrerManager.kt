package org.merakilearn

import android.app.Application
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.android.installreferrer.api.ReferrerDetails
import org.merakilearn.datasource.UserRepo

/**
 * Reads the Play install link once and keeps it on this phone. The app reads it here to pick the member's centre and
 * the partner's course. It is not sent to the server.
 */
class InstallReferrerManager(val application: Application, val userRepo: UserRepo) {

    fun checkReferrer() {
        if (userRepo.installReferrerFetched) return
        val referrerClient = InstallReferrerClient.newBuilder(application).build()
        referrerClient.startConnection(object : InstallReferrerStateListener {

            override fun onInstallReferrerSetupFinished(responseCode: Int) {
                when (responseCode) {
                    InstallReferrerClient.InstallReferrerResponse.OK -> {
                        val response: ReferrerDetails = referrerClient.installReferrer
                        val referrerUrl: String = response.installReferrer
                        userRepo.installReferrer = referrerUrl
                        userRepo.installReferrerFetched = true
                    }
                }

                referrerClient.endConnection()
            }

            override fun onInstallReferrerServiceDisconnected() {
                // Try to restart the connection on the next request to
                // Google Play by calling the startConnection() method.
            }
        })
    }
}
