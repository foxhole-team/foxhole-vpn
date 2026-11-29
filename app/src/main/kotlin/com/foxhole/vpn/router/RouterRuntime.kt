package com.foxhole.vpn.router

internal class RouterRuntime(
    val wizard: RouterWizardCoordinator,
    val control: RouterControlCoordinator,
    val pairingStore: RouterPairingStore,
    val preferenceStore: RouterControlPreferenceStore,
    val home: RouterHomeAutomationManager,
    val profileProbe: RouterProfileAutoProbe,
    val smartHome: RouterHomeReturnMonitor,
) : AutoCloseable {
    override fun close() {
        wizard.close()
        control.close()
    }
}
