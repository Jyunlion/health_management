package io.github.jyunlion.healthhub.lock

class FakeLockSetting(override var enabled: Boolean = false) : LockSetting

class FakeAuthenticator(var available: Boolean = true) : DeviceAuthenticator {
    var requests = 0
    private var pending: (() -> Unit)? = null

    override fun isAvailable() = available

    override fun authenticate(onSuccess: () -> Unit) {
        requests++
        pending = onSuccess
    }

    fun succeed() = checkNotNull(pending)()
}
