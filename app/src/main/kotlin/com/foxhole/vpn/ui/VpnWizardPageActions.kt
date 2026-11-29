package com.foxhole.vpn.ui

import com.foxhole.vpn.router.RouterWizardCoordinator
import com.foxhole.vpn.router.RouterWizardPath
import kotlinx.coroutines.Job

internal class VpnWizardPageActions(
    private val wizard: RouterWizardCoordinator,
    private val isCurrent: () -> Boolean,
    private val launch: (CharArray?, suspend () -> Unit) -> Unit,
    private val job: () -> Job?,
    private val requestAccess: (() -> Unit) -> Unit,
    private val inspectAddress: suspend (String, Boolean) -> Unit,
    private val failure: () -> Unit,
    private val openSetup: () -> Unit,
) {
    fun actions(): RouterWizardActions = RouterWizardActions(
        inspect = { inspect(it, false) },
        setupAddress = { inspect(it, true) },
        trust = { runIfCurrent(wizard::acceptIdentity) },
        installProtocols = { if (isCurrent()) wizard.installation.installProtocols(it) },
        installCompactSelection = { protocols, server ->
            if (isCurrent()) {
                wizard.installation.installProtocols(
                    protocols,
                    server
                )
            }
        },
        confirmInstallProtocols = { runIfCurrent(wizard.installation::confirmInstallProtocols) },
        confirmCompatibility = { runIfCurrent(wizard.installation::confirmCompatibility) },
        login = ::login,
        loginKey = ::loginWithKey,
        newPin = { pin -> withCredential(pin) { wizard.changePin(pin) } },
        install = { runIfCurrent(wizard::install) },
        options = { if (isCurrent()) wizard.options(it) },
        finish = { pin -> withCredential(pin) { wizard.finish(pin) } },
        failure = failure,
        foreground = { if (isCurrent()) wizard.webReturn.refresh() },
        background = wizard.webReturn::backgrounded,
        openRouterSetup = openSetup,
    )

    private fun inspect(address: String, setup: Boolean) {
        requestAccess {
            if (setup) wizard.begin(RouterWizardPath.SETUP, null, addingNew = wizard.isAddingRouter)
            launch(null) { inspectAddress(address, setup) }
        }
    }

    private fun runIfCurrent(action: suspend () -> Unit) {
        if (isCurrent()) launch(null, action)
    }

    private fun withCredential(credential: CharArray?, action: suspend () -> Unit) {
        if (isCurrent()) launch(credential, action) else credential?.fill('\u0000')
    }

    private suspend fun login(credential: CharArray) {
        if (isCurrent()) {
            val owned = credential.copyOf()
            launch(owned) { wizard.login(owned) }
        } else {
            credential.fill('\u0000')
        }
    }

    private suspend fun loginWithKey(key: ByteArray, passphrase: CharArray) {
        if (isCurrent() && job()?.isActive != true) {
            val ownedKey = key.copyOf()
            val ownedPassphrase = passphrase.copyOf()
            launch(ownedPassphrase) { wizard.loginWithKey(ownedKey, ownedPassphrase) }
            job()?.invokeOnCompletion { ownedKey.fill(0) }
        }
    }
}
