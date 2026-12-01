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
    recovery_errors = []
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
                source.replace(destination)
                published.append(destination)
        except OSError as publish_error:
            for destination in reversed(published):
                backup = backups.get(destination)
                try:
                    if backup is not None:
                        backup.replace(destination)
                    else:
                        destination.unlink()
                except OSError as error:
                    recovery_errors.append(f"{destination} (backup: {backup}): {error}")
            if recovery_errors:
                raise OSError("Atlas rollback incomplete: " + "; ".join(recovery_errors)) from publish_error
            raise
    finally:
        if not recovery_errors:
            rmtree(directory)
