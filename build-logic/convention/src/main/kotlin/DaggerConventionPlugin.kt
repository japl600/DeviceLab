import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Dagger 2 (without Hilt) through KSP. Applied to every module that declares @Inject constructors, so each module
 * generates its own factories. Works in both JVM and Android modules.
 */
class DaggerConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.google.devtools.ksp")

            dependencies {
                add("implementation", libs.library("dagger"))
                add("ksp", libs.library("dagger-compiler"))
            }
        }
    }
}
