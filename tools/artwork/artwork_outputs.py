"""Publish matching atlas images and coordinates from a project-local staging directory."""

from pathlib import Path
from shutil import copy2, rmtree
from tempfile import mkdtemp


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
            if destination.exists():
                backup = directory / str(index)
                copy2(destination, backup)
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
            rmtree(directory)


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
