plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")

}

android { namespace = "com.example.networklayer" }

dependencies {
    // org.json is part of Android but only stubbed on the JVM: use the real library in tests
    testImplementation("org.json:json:20231013")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("app.cash.turbine:turbine:1.1.0")             // Flow assertions
    testImplementation("io.mockk:mockk:1.13.11")                     // mocks for collaborators
    testImplementation("org.robolectric:robolectric:4.12.2")         // Android framework on the JVM
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation("androidx.arch.core:core-testing:2.2.0")      // InstantTaskExecutorRule (LiveData)
}
