import io
import sys
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gradle_retry


CI_429_LOG = """
> Task :app:testDebugUnitTest FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Execution failed for task ':app:testDebugUnitTest'.
> Could not resolve all files for configuration ':app:debugUnitTestRuntimeClasspath'.
   > Failed to transform nativeruntime-dist-compat-1.0.16.jar (org.robolectric:nativeruntime-dist-compat:1.0.16)
      > Could not download nativeruntime-dist-compat-1.0.16.jar (org.robolectric:nativeruntime-dist-compat:1.0.16)
         > Could not get resource 'https://repo.maven.apache.org/maven2/org/robolectric/nativeruntime-dist-compat/1.0.16/nativeruntime-dist-compat-1.0.16.jar'.
            > Could not GET 'https://repo.maven.apache.org/maven2/org/robolectric/nativeruntime-dist-compat/1.0.16/nativeruntime-dist-compat-1.0.16.jar'. Received status code 429 from server: Too Many Requests
BUILD FAILED in 2m
"""

RELEASE_429_LOG = """
> Task :app:mergeReleaseNativeLibs FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Execution failed for task ':app:mergeReleaseNativeLibs'.
> Could not resolve all files for configuration ':app:releaseRuntimeClasspath'.
   > Failed to transform listenablefuture-1.0.jar (com.google.guava:listenablefuture:1.0)
      > Could not download listenablefuture-1.0.jar (com.google.guava:listenablefuture:1.0)
         > Could not GET 'https://repo.maven.apache.org/maven2/com/google/guava/listenablefuture/1.0/listenablefuture-1.0.jar'. Received status code 429 from server: Too Many Requests
BUILD FAILED in 21s
"""

UNIT_TEST_FAILURE_LOG = """
> Task :app:testDebugUnitTest FAILED
FooTest > bar FAILED
    java.lang.AssertionError: expected:<1> but was:<2>
123 tests completed, 1 failed
There were failing tests. See the report at: file:///tmp/report
FAILURE: Build failed with an exception.
* What went wrong:
Execution failed for task ':app:testDebugUnitTest'.
BUILD FAILED in 1m 12s
"""

COMPILE_FAILURE_LOG = """
> Task :app:compileDebugKotlin FAILED
e: file:///agent/repos/CiliCili/app/src/main/java/com/lanhan/cilicili/MainActivity.kt:12:5 Unresolved reference: missingSymbol
FAILURE: Build failed with an exception.
* What went wrong:
Execution failed for task ':app:compileDebugKotlin'.
> Compilation error. See log for more details
BUILD FAILED in 18s
"""

JAVA_COMPILE_FAILURE_LOG = """
> Task :app:compileDebugJavaWithJavac FAILED
/agent/repos/CiliCili/app/src/main/java/com/lanhan/cilicili/Foo.java:8: error: cannot find symbol
        missingSymbol();
        ^
FAILURE: Build failed with an exception.
* What went wrong:
Execution failed for task ':app:compileDebugJavaWithJavac'.
> Compilation failed; see the compiler error output for details.
BUILD FAILED in 12s
"""

COMPILE_CLASSPATH_429_LOG = """
> Task :app:compileDebugKotlin FAILED
FAILURE: Build failed with an exception.
* What went wrong:
Execution failed for task ':app:compileDebugKotlin'.
> Could not resolve all files for configuration ':app:debugCompileClasspath'.
   > Could not download core-ktx-1.16.0.aar (androidx.core:core-ktx:1.16.0)
      > Could not GET 'https://repo.maven.apache.org/maven2/androidx/core/core-ktx/1.16.0/core-ktx-1.16.0.aar'. Received status code 429 from server: Too Many Requests
BUILD FAILED in 24s
"""

MISSING_ARTIFACT_LOG = """
FAILURE: Build failed with an exception.
* What went wrong:
Could not resolve all files for configuration ':app:debugCompileClasspath'.
> Could not find com.example:missing-lib:9.9.9.
  Searched in the following locations:
    - https://repo.maven.apache.org/maven2/com/example/missing-lib/9.9.9/missing-lib-9.9.9.pom
> Could not GET 'https://repo.maven.apache.org/maven2/com/example/missing-lib/9.9.9/missing-lib-9.9.9.pom'. Received status code 404 from server: Not Found
BUILD FAILED
"""


class GradleRetryClassificationTest(unittest.TestCase):
    def test_ci_maven_429_is_retryable_even_when_test_task_failed(self):
        self.assertTrue(gradle_retry.should_retry(CI_429_LOG))
        self.assertFalse(gradle_retry.is_deterministic_failure(CI_429_LOG))

    def test_release_maven_429_is_retryable(self):
        self.assertTrue(gradle_retry.should_retry(RELEASE_429_LOG))

    def test_unit_test_regression_fails_fast(self):
        self.assertTrue(gradle_retry.is_deterministic_failure(UNIT_TEST_FAILURE_LOG))
        self.assertFalse(gradle_retry.should_retry(UNIT_TEST_FAILURE_LOG))

    def test_compile_error_fails_fast(self):
        self.assertTrue(gradle_retry.is_deterministic_failure(COMPILE_FAILURE_LOG))
        self.assertFalse(gradle_retry.should_retry(COMPILE_FAILURE_LOG))
        self.assertTrue(gradle_retry.is_deterministic_failure(JAVA_COMPILE_FAILURE_LOG))
        self.assertFalse(gradle_retry.should_retry(JAVA_COMPILE_FAILURE_LOG))

    def test_compile_task_classpath_429_is_retryable(self):
        self.assertFalse(gradle_retry.is_deterministic_failure(COMPILE_CLASSPATH_429_LOG))
        self.assertTrue(gradle_retry.should_retry(COMPILE_CLASSPATH_429_LOG))

    def test_missing_artifact_404_is_not_retried(self):
        self.assertTrue(gradle_retry.is_permanent_resolution_failure(MISSING_ARTIFACT_LOG))
        self.assertFalse(gradle_retry.should_retry(MISSING_ARTIFACT_LOG))

    def test_network_timeouts_and_5xx_are_retryable(self):
        samples = (
            "Could not GET 'https://repo.maven.apache.org/maven2/foo.jar'. Read timed out",
            "java.net.SocketTimeoutException: timeout",
            "java.net.UnknownHostException: repo.maven.apache.org",
            "Connection reset",
            "Received status code 503 from server: Service Unavailable",
            "Received status code 502 from server: Bad Gateway",
            "Received status code 504 from server: Gateway Timeout",
        )
        for sample in samples:
            with self.subTest(sample=sample):
                self.assertTrue(gradle_retry.should_retry(sample))

    def test_backoff_schedule_is_progressive(self):
        self.assertEqual(15, gradle_retry.backoff_seconds(1))
        self.assertEqual(30, gradle_retry.backoff_seconds(2))
        self.assertEqual(30, gradle_retry.backoff_seconds(3))


class GradleRetryLoopTest(unittest.TestCase):
    def test_success_on_first_attempt_does_not_sleep(self):
        runner = mock.Mock(return_value=(0, "BUILD SUCCESSFUL"))
        sleeper = mock.Mock()
        code = gradle_retry.run_with_retry(
            ["bash", "./gradlew", "testDebugUnitTest"],
            runner=runner,
            sleeper=sleeper,
        )
        self.assertEqual(0, code)
        runner.assert_called_once_with(["bash", "./gradlew", "testDebugUnitTest"])
        sleeper.assert_not_called()

    def test_transient_failure_retries_then_succeeds(self):
        runner = mock.Mock(
            side_effect=[
                (1, CI_429_LOG),
                (0, "BUILD SUCCESSFUL"),
            ]
        )
        sleeper = mock.Mock()
        with mock.patch("sys.stdout", new=io.StringIO()):
            code = gradle_retry.run_with_retry(
                ["bash", "./gradlew", "testDebugUnitTest", "--no-daemon"],
                runner=runner,
                sleeper=sleeper,
            )
        self.assertEqual(0, code)
        self.assertEqual(2, runner.call_count)
        self.assertEqual(
            ["bash", "./gradlew", "testDebugUnitTest", "--no-daemon", "--refresh-dependencies"],
            runner.call_args_list[1].args[0],
        )
        sleeper.assert_called_once_with(15)

    def test_deterministic_failure_does_not_retry(self):
        runner = mock.Mock(return_value=(1, UNIT_TEST_FAILURE_LOG))
        sleeper = mock.Mock()
        with mock.patch("sys.stdout", new=io.StringIO()):
            code = gradle_retry.run_with_retry(
                ["bash", "./gradlew", "testDebugUnitTest"],
                runner=runner,
                sleeper=sleeper,
            )
        self.assertEqual(1, code)
        runner.assert_called_once()
        sleeper.assert_not_called()

    def test_exhausted_transient_retries_return_last_exit_code(self):
        runner = mock.Mock(return_value=(1, RELEASE_429_LOG))
        sleeper = mock.Mock()
        with mock.patch("sys.stdout", new=io.StringIO()):
            code = gradle_retry.run_with_retry(
                ["bash", "./gradlew", "assembleRelease"],
                attempts=3,
                runner=runner,
                sleeper=sleeper,
            )
        self.assertEqual(1, code)
        self.assertEqual(3, runner.call_count)
        self.assertEqual([mock.call(15), mock.call(30)], sleeper.call_args_list)

    def test_parse_args_requires_command_after_separator(self):
        args = gradle_retry.parse_args(
            ["--", "bash", "./gradlew", "testDebugUnitTest", "--no-daemon"]
        )
        self.assertEqual(
            ["bash", "./gradlew", "testDebugUnitTest", "--no-daemon"],
            args.command,
        )
        self.assertEqual(3, args.attempts)
        self.assertEqual((15, 30), args.backoff_seconds)


if __name__ == "__main__":
    unittest.main()
