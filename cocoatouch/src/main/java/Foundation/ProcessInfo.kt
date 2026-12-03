package Foundation


// The process the app runs in. `environment` is the process's environment variables.
class ProcessInfo private constructor() {

    val environment: Map<String, String>
        get() {
            return System.getenv()
        }

    companion object {

        val processInfo = ProcessInfo()
    }
}
