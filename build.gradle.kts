import java.time.Duration

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
}

subprojects {
    dependencyLocking {
        lockAllConfigurations()
    }

    tasks.withType<Test>().configureEach {
        timeout = Duration.ofMinutes(10)
        addTestListener(object : TestListener {
            override fun beforeSuite(suite: TestDescriptor) = Unit
            override fun beforeTest(test: TestDescriptor) = Unit
            override fun afterSuite(suite: TestDescriptor, result: TestResult) = Unit
            override fun afterTest(test: TestDescriptor, result: TestResult) {
                if (result.endTime - result.startTime > 60_000) {
                    logger.error("Test ran for over a minute: ${test.className}.${test.name}")
                }
            }
        })
    }
}
