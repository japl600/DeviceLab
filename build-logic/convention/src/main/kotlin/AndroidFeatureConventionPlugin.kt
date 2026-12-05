import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** A screen module: Fragments with XML layouts and ViewBinding, a ViewModel, and Dagger 2 injection. */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("devicelab.android.library")
            pluginManager.apply("devicelab.dagger")

            extensions.configure<LibraryExtension> {
                buildFeatures.viewBinding = true
            }

            dependencies {
                add("implementation", project(":core:domain"))
                add("implementation", libs.library("androidx-fragment-ktx"))
                add("implementation", libs.library("androidx-lifecycle-viewmodel-ktx"))
                add("implementation", libs.library("androidx-lifecycle-runtime-ktx"))
                add("implementation", libs.library("androidx-navigation-fragment-ktx"))
                add("implementation", libs.library("androidx-recyclerview"))
                add("implementation", libs.library("material"))

                add("testImplementation", project(":core:testing"))
                add("testImplementation", libs.library("junit"))
                add("testImplementation", libs.library("kotlin-test"))
                add("testImplementation", libs.library("kotlinx-coroutines-test"))
                add("testImplementation", libs.library("turbine"))
            }
        }
    }
}
