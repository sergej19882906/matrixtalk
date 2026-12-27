"""Publish a checked complete set, without replacing already published assets."""
import importlib.util
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys


# -I excludes this directory from sys.path; load only our trusted adjacent helper.
_spec = importlib.util.spec_from_file_location("release_metadata", Path(__file__).resolve().with_name("release_metadata.py"))
_metadata = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_metadata)


def gh(*args):
    return subprocess.run(["gh", *map(str, args)], check=True, capture_output=True, text=True).stdout


def _unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"Duplicate JSON key: {key}")
        result[key] = value
    return result


def _json(text):
    return json.loads(text, object_pairs_hook=_unique_object)


def _checked_files(tag, root, notes):
    match = _metadata.VERSION_PATTERN.fullmatch(tag[1:]) if isinstance(tag, str) and tag.startswith("v") else None
    if not match or any(len(part) > len(str(limit)) or int(part) > limit
                        for part, limit in zip(match.groups(), (255, 255, 65535))):
        raise ValueError("Invalid release tag")
    manifest_path = root / "release-manifest.json"
    if manifest_path.is_symlink() or not manifest_path.is_file():
        raise ValueError("Missing or unsafe release-manifest.json")
    manifest = _json(manifest_path.read_text(encoding="utf-8"))
    if not isinstance(manifest, dict) or manifest.get("tag") != tag or manifest.get("version") != tag[1:]:
        raise ValueError("Artifact manifest version/tag does not match")
    code = manifest.get("version_code")
    if type(code) is not int or not 1 <= code <= 2100000000:
        raise ValueError("Artifact manifest has invalid version_code")
    metadata = {"version": tag[1:], "version_code": code, "tag": tag}
    # Recompute filenames, count, compiled APK debug flag, sizes and digests rather
    # than trusting a prior validation step or untrusted paths in the JSON.
    actual = _metadata.artifact_manifest(metadata, root)
    if manifest != actual:
        raise ValueError("Artifact manifest does not match the checked packages")
    if any(Path(asset["path"]).name != asset["path"] for asset in actual["artifacts"]):
        raise ValueError("Publication packages must be directly inside the artifact directory")
    notes = Path(notes)
    if notes.is_symlink() or not notes.is_file() or not notes.read_text(encoding="utf-8").strip():
        raise ValueError("Missing, empty or unsafe release notes")
    return sorted(root / asset["path"] for asset in actual["artifacts"]), manifest_path


def _asset_sizes(info):
    if not isinstance(info, dict) or not isinstance(info.get("assets"), list):
        raise ValueError("Invalid GitHub release assets response")
    sizes = {}
    for item in info["assets"]:
        if (not isinstance(item, dict) or not isinstance(item.get("name"), str)
                or type(item.get("size")) is not int or item["size"] < 0 or item["name"] in sizes):
            raise ValueError("Invalid or duplicate GitHub release asset")
        sizes[item["name"]] = item["size"]
    return sizes


def _asset_digests(info):
    """The sha256 digests GitHub reports for the uploaded assets."""
    if not isinstance(info, dict) or not isinstance(info.get("assets"), list):
        raise ValueError("Invalid GitHub release assets response")
    digests = {}
    for item in info["assets"]:
        if not isinstance(item, dict) or not isinstance(item.get("name"), str):
            raise ValueError("Invalid GitHub release asset")
        digest = item.get("digest")
        if digest is not None and (not isinstance(digest, str) or not digest.startswith("sha256:")):
            raise ValueError("Invalid GitHub release asset digest")
        digests[item["name"]] = digest
    return digests


def _local_digest(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return "sha256:" + digest.hexdigest()


def _compare_remote(paths, sizes, digests, allow_missing):
    """Names of the assets that are still missing; every present asset must match exactly."""
    expected = {path.name: path for path in paths}
    unexpected = sorted(set(sizes) - set(expected))
    if unexpected:
        raise ValueError("Unexpected assets in the release: " + ", ".join(unexpected))
    missing = []
    for name, path in expected.items():
        if name not in sizes:
            if allow_missing:
                missing.append(path)
                continue
            raise ValueError(f"Missing uploaded package: {name}")
        if sizes[name] != path.stat().st_size:
            raise ValueError(f"Uploaded package has a different size: {name}")
        remote = digests.get(name)
        if remote is None:
            raise ValueError(f"Uploaded package has no SHA-256 digest: {name}")
        if remote != _local_digest(path):
            raise ValueError(f"Uploaded package has a different digest: {name}")
    return missing


def _published_releases():
    """The published releases with their version and their publication date."""
    releases = _json(gh("release", "list", "--limit", "1000", "--json", "tagName,isDraft,isPrerelease,publishedAt"))
    if not isinstance(releases, list):
        raise ValueError("Invalid GitHub latest-release list response")
    result = []
    for release in releases:
        if (not isinstance(release, dict) or not isinstance(release.get("tagName"), str)
                or type(release.get("isDraft")) is not bool or type(release.get("isPrerelease")) is not bool):
            raise ValueError("Invalid GitHub latest-release list entry")
        if release["isDraft"] or release["isPrerelease"]:
            continue
        match = _metadata.VERSION_PATTERN.fullmatch(release["tagName"][1:]) if release["tagName"].startswith("v") else None
        # Only canonical, MSI-compatible stable tags can be built by this pipeline.
        if match and all(len(part) <= len(str(limit)) and int(part) <= limit
                         for part, limit in zip(match.groups(), (255, 255, 65535))):
            published = release.get("publishedAt")
            if published is not None and not isinstance(published, str):
                raise ValueError("Invalid GitHub release publication date")
            result.append((tuple(map(int, match.groups())), published))
    return result


def _latest_flag(tag, releases=None):
    """
    Whether this release may take the badge of the latest release.

    The badge belongs to the newest version of the current line. A release of
    another line (an old release from before the numbering changed, like
    v17.1.2 of an earlier scheme) must not hold the badge of a newer release
    of the current line; only a release without a date is treated as unknown
    and keeps the badge where it is.
    """
    current = tuple(map(int, tag[1:].split(".")))
    for version, published in (releases if releases is not None else _published_releases()):
        if version <= current:
            continue
        # v17.1.2 is the last release of the documented legacy numbering scheme and
        # must not capture the badge from the current line. Every other newer
        # semantic version (including a newer major) keeps the badge where it is.
        if version == (17, 1, 2) and current[0] < 17 and published is not None:
            continue
        return "--latest=false"
    return "--latest"


def _release_is_latest(tag):
    """Whether GitHub marks this release as the latest one of the repository.

    The flag is only known to the list of the releases: `gh release view` has no
    such field.
    """
    releases = _json(gh("release", "list", "--limit", "1000", "--json", "tagName,isLatest"))
    if not isinstance(releases, list):
        raise ValueError("Invalid GitHub release list response")
    for release in releases:
        if not isinstance(release, dict) or not isinstance(release.get("tagName"), str):
            raise ValueError("Invalid GitHub release list entry")
        if release["tagName"] != tag:
            continue
        if type(release.get("isLatest")) is not bool:
            raise ValueError("Invalid GitHub release state")
        return release["isLatest"]
    return False


def _ensure_latest_badge(tag):
    """Set the badge through gh, which handles release IDs and make_latest typing."""
    if _release_is_latest(tag):
        return
    gh("release", "edit", tag, "--latest")
    if not _release_is_latest(tag):
        raise ValueError("The release did not become the latest one")


def publish(tag, directory, notes):
    root = Path(directory).resolve()
    files, manifest_path = _checked_files(tag, root, notes)
    expected = [*files, manifest_path]
    # Absolute local paths cannot be mistaken for gh options if a directory or
    # notes filename supplied by the caller starts with '-'.
    notes = str(Path(notes).resolve())
    existing = subprocess.run(["gh", "release", "view", tag, "--json", "isDraft,assets"], capture_output=True, text=True)
    if existing.returncode:
        # Only a recognized not-found response permits creation. A successful
        # list after a transient/auth error does not make that error a 404.
        not_found = re.fullmatch(r"(?:release not found|HTTP 404: Not Found(?: \([^\r\n]+\))?)", existing.stderr.strip(), re.IGNORECASE)
        if not not_found:
            raise ValueError("Release lookup failed; refusing to infer absence")
        remote = _json(gh("release", "list", "--limit", "1000", "--json", "tagName"))
        if not isinstance(remote, list) or any(not isinstance(item, dict) or not isinstance(item.get("tagName"), str) for item in remote):
            raise ValueError("Invalid GitHub release list response")
        if any(item["tagName"] == tag for item in remote):
            raise ValueError("Release lookup failed for an existing release")
        gh("release", "create", tag, "--draft", "--verify-tag", "--title", f"MatrixTalk {tag}", "--notes-file", notes)
        info = _json(gh("release", "view", tag, "--json", "isDraft,assets"))
    else:
        info = _json(existing.stdout)
    if not isinstance(info, dict) or type(info.get("isDraft")) is not bool:
        raise ValueError("Invalid GitHub release draft state")
    if not info["isDraft"]:
        # A public release must be complete: every package and the manifest are
        # compared by size and digest before anything else is done.
        _compare_remote(expected, _asset_sizes(info), _asset_digests(info), allow_missing=False)
        # A release that was published by hand (or by a failed run) may still
        # miss the badge of the latest release: it is checked and set here.
        if _latest_flag(tag) == "--latest":
            _ensure_latest_badge(tag)
        print(f"Release {tag} already published with the complete asset set; leaving assets unchanged")
        return
    missing = _compare_remote(expected, _asset_sizes(info), _asset_digests(info), allow_missing=True)
    if missing:
        # A draft may still miss assets; they are uploaded without replacing anything.
        gh("release", "upload", tag, *map(str, missing))
    info = _json(gh("release", "view", tag, "--json", "isDraft,assets"))
    _compare_remote(expected, _asset_sizes(info), _asset_digests(info), allow_missing=False)
    if info.get("isDraft") is not True:
        raise ValueError("Release is no longer a draft; refusing to change public metadata")
    latest = _latest_flag(tag)
    gh("release", "edit", tag, "--draft=false", "--notes-file", notes, latest)
    if latest == "--latest":
        # The badge of the latest release is checked: the CLI does not always
        # move it, and a release that was published by hand may miss it.
        _ensure_latest_badge(tag)
    print(f"Published {tag} with APK, MSI, DMG, DEB and AppImage")


if __name__ == "__main__":
    try:
        if len(sys.argv) != 4:
            raise ValueError("Usage: publish-release.py TAG ARTIFACT_DIRECTORY NOTES_FILE")
        publish(*sys.argv[1:])
    except (ValueError, KeyError, OSError, subprocess.CalledProcessError) as error:
        print(f"Release publication failed: {type(error).__name__}: {error if not isinstance(error, subprocess.CalledProcessError) else 'GitHub CLI request failed'}", file=sys.stderr)
        sys.exit(1)
