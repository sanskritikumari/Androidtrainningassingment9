pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "UnitAutomation"

// One module per assignment: the business logic copied from that project + its unit tests
include(":a1-concepts")     // Assignment 1   Android concepts (Room, ViewModel, prefs, receiver)
include(":a2-taskflow")     // Assignment 2   TaskFlow 2.0 (repository, DataStore, Flow ViewModels, migration)
include(":a3-lifecycle")    // Assignment 3   Lifecycle log + saved data
include(":a4-taskrunner")   // Assignment 4   Sync vs async engine
include(":a4ii-threading")  // Assignment 4(ii) Threading engine (primes, executors, priority)
include(":a5-network")      // Assignment 5   Network layer + JSON parsing
include(":a7-shop")         // Assignment 7   Jetpack Shop shared state
include(":a8-config")       // Assignment 8   Config rules (SDK levels, permissions, devices)
