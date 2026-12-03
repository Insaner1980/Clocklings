"""Publish matching atlas images and coordinates from a project-local staging directory."""

from contextlib import contextmanager
from pathlib import Path
import sqlite3
import warnings
from shutil import copy2, rmtree
from tempfile import TemporaryDirectory, mkdtemp


ATLAS_STAGE_PREFIX = ".atlas-stage-"


@contextmanager
def publication_lock():
    # SQLite releases the writer lock even if the publishing process exits unexpectedly.
    scratch = Path(__file__).resolve().parents[2] / ".scratch"
    scratch.mkdir(exist_ok=True)
    connection = sqlite3.connect(scratch / "artwork-publication.sqlite")
    try:
        connection.execute("BEGIN IMMEDIATE")
        yield
    finally:
        connection.close()


@contextmanager
def staged_atlases(output):
    output.mkdir(parents=True, exist_ok=True)
    with TemporaryDirectory(dir=output, prefix=ATLAS_STAGE_PREFIX) as directory:
        stage = Path(directory)
        yield stage
        with publication_lock():
            publish_together({path: output / path.name for path in stage.iterdir()})


def publish_together(files: dict[Path, Path]) -> None:
    """Restore the old set if replacing one of the files fails."""
    if not files:
        return
    output_dir = next(iter(files.values())).parent
    output_dir.mkdir(parents=True, exist_ok=True)
    directory = Path(mkdtemp(prefix="atlas-backups-", dir=output_dir))
    cleanup = True
    try:
        backups = {}
        published = []
        for index, (source, destination) in enumerate(files.items()):
            if not source.is_file():
                raise FileNotFoundError(source)
            destination.parent.mkdir(parents=True, exist_ok=True)
            if destination.exists() or destination.is_symlink():
                backup = directory / str(index)
                copy2(destination, backup, follow_symlinks=False)
                backups[destination] = backup
        try:
            for source, destination in files.items():
                published.append((source, destination))
                source.replace(destination)
        except BaseException as publish_error:
            cleanup = False
            _restore_published(published, backups, publish_error)
            cleanup = True
            raise
    finally:
        if cleanup:
            try:
                rmtree(directory)
            except OSError as error:
                warnings.warn(f"Could not remove atlas backups in {directory}: {error}", stacklevel=2)


def _restore_published(published, backups, publish_error):
    recovery_errors = []
    for source, destination in reversed(published):
        backup = backups.get(destination)
        try:
            if source.exists():
                continue  # The staged file was never moved.
            if backup is not None:
                backup.replace(destination)
            else:
                destination.unlink(missing_ok=True)
        except OSError as error:
            recovery_errors.append(f"{destination} (backup: {backup}): {error}")
    if recovery_errors:
        raise OSError("Atlas rollback incomplete: " + "; ".join(recovery_errors)) from publish_error
