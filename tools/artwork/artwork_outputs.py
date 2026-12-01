"""Publish matching atlas images and coordinates from a project-local staging directory."""

from pathlib import Path
from shutil import copy2
from tempfile import TemporaryDirectory


def publish_together(files: dict[Path, Path]) -> None:
    """Restore the old set if replacing one of the files fails."""
    if not files:
        return
    with TemporaryDirectory(dir=next(iter(files)).parent) as directory:
        backups = {}
        published = []
        for index, (source, destination) in enumerate(files.items()):
            if not source.is_file():
                raise FileNotFoundError(source)
            destination.parent.mkdir(parents=True, exist_ok=True)
            if destination.exists():
                backup = Path(directory) / str(index)
                copy2(destination, backup)
                backups[destination] = backup
        try:
            for source, destination in files.items():
                source.replace(destination)
                published.append(destination)
        except OSError:
            for destination in reversed(published):
                if destination in backups:
                    backups[destination].replace(destination)
                else:
                    destination.unlink()
            raise
