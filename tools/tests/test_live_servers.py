"""Exercise the live-server harness's cleanup without starting a server."""

import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import MagicMock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "live_servers"))
import containers
import stalwart


class FailingContainer(containers.Container):
    name = "failing"
    image = "failing:1"

    def options(self):
        return []

    def provision(self):
        raise RuntimeError("refused")


class LiveServerCleanupTests(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.work = Path(folder.name)

    def test_a_container_that_fails_to_set_up_is_logged_and_removed(self):
        commands = []

        def docker(*args, check=True):
            commands.append(args)
            output = {"create": "c0ffee\n", "logs": "why it failed"}.get(args[0], "")
            return subprocess.CompletedProcess(args, 0, stdout=output, stderr="")

        with (
            patch.object(containers, "docker", docker),
            self.assertRaisesRegex(RuntimeError, "refused"),
            FailingContainer(self.work),
        ):
            self.fail("The server did not start")

        started = commands.index(("start", "c0ffee"))
        after = commands[started + 1 :]
        self.assertIn(("rm", "-f", "c0ffee"), after)
        self.assertIn(("network", "rm", containers.NETWORK), after)
        self.assertEqual("why it failed", (self.work / "failing/server.log").read_text())

    def test_a_second_run_leaves_the_first_ones_container_alone(self):
        commands = []

        def docker(*args, check=True):
            commands.append(args)
            taken = args[0] == "create"
            return subprocess.CompletedProcess(args, int(taken), stdout="", stderr="name in use")

        with (
            patch.object(containers, "docker", docker),
            self.assertRaisesRegex(RuntimeError, "name in use"),
            FailingContainer(self.work),
        ):
            self.fail("The server did not start")

        self.assertEqual(["network", "create"], [command[0] for command in commands])

    def test_docker_runs_directly_where_the_daemon_answers_without_the_group(self):
        ran = []

        def run(command, **_):
            ran.append(command)
            return subprocess.CompletedProcess(command, 0)

        containers._needs_docker_group.cache_clear()
        self.addCleanup(containers._needs_docker_group.cache_clear)
        with (
            patch.object(containers.os, "access", return_value=False),
            patch.object(containers.shutil, "which", return_value="/usr/bin/sg"),
            patch.object(containers.subprocess, "run", run),
        ):
            containers.docker("ps")

        self.assertEqual(["docker", "ps"], ran[-1])

    def test_a_stalwart_that_never_answers_is_stopped(self):
        process = MagicMock()
        with (
            patch.object(stalwart.subprocess, "Popen", return_value=process),
            patch.object(stalwart, "wait_for", side_effect=OSError("no answer")),
            self.assertRaisesRegex(OSError, "no answer"),
            stalwart.Stalwart(self.work, Path("stalwart")),
        ):
            self.fail("The server did not start")

        process.terminate.assert_called_once()

    def test_a_stalwart_that_ignores_the_stop_is_killed(self):
        server = stalwart.Stalwart(self.work, Path("stalwart"))
        process = server.process = MagicMock()
        process.wait.side_effect = [subprocess.TimeoutExpired("stalwart", 30), 0]

        server._stop()

        process.kill.assert_called_once()
        self.assertIsNone(server.process)


if __name__ == "__main__":
    unittest.main()
