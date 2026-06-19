import org.gradle.api.file.Directory
import org.gradle.api.tasks.Delete

allprojects {
    repositories {
        google()
        mavenCentral()
    }
}

val newBuildDir: Directory =
    rootProject.layout.buildDirectory
        .dir("../../build")
        .get()
rootProject.layout.buildDirectory.set(newBuildDir)

subprojects {
    val newSubprojectBuildDir: Directory = newBuildDir.dir(project.name)
    project.layout.buildDirectory.set(newSubprojectBuildDir)

    plugins.withId("com.android.library") {
        extensions.findByName("android")?.let { androidExtension ->
            val getNamespace = androidExtension.javaClass.methods.firstOrNull {
                it.name == "getNamespace" && it.parameterCount == 0
            }
            val setNamespace = androidExtension.javaClass.methods.firstOrNull {
                it.name == "setNamespace" && it.parameterCount == 1 && it.parameterTypes[0] == String::class.java
            }
            val namespace = getNamespace?.invoke(androidExtension) as? String

            if (namespace.isNullOrBlank() && setNamespace != null) {
                val fallbackNamespace = project.group.toString()
                    .takeIf { it.isNotBlank() && it != "unspecified" }
                    ?: "com.ventourkid.${project.name.replace(Regex("[^A-Za-z0-9_]"), "_")}"

                setNamespace.invoke(androidExtension, fallbackNamespace)
            }
        }
    }

    project.evaluationDependsOn(":app")
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
