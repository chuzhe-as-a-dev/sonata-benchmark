import argparse
import contextlib
import csv
import functools
import itertools
import json
import re
import shlex
import subprocess
import sys
import time
import traceback
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path

import requests


MEASUREMENT_FIELDS = [
    "Ok TPS",
    "Ok Avg (ms)",
    "Ok P50 (ms)",
    "Ok P90 (ms)",
    "Ok P99 (ms)",
    "Ok Max (ms)",
    "Retryable Failure TPS",
    "Retryable Failure Avg (ms)",
    "Retryable Failure P50 (ms)",
    "Retryable Failure P90 (ms)",
    "Retryable Failure P99 (ms)",
    "Retryable Failure Max (ms)",
    "Expected Failure TPS",
    "Expected Failure Avg (ms)",
    "Expected Failure P50 (ms)",
    "Expected Failure P90 (ms)",
    "Expected Failure P99 (ms)",
    "Expected Failure Max (ms)",
    "Indeterminate Outcome TPS",
    "Indeterminate Outcome Avg (ms)",
    "Indeterminate Outcome P50 (ms)",
    "Indeterminate Outcome P90 (ms)",
    "Indeterminate Outcome P99 (ms)",
    "Indeterminate Outcome Max (ms)",
]

OUTCOMES = [
    ("success", "success"),
    ("retryable_failure", "retryableFailure"),
    ("expected_failure", "expectedFailure"),
    ("indeterminate_outcome", "indeterminateOutcome"),
    ("overall", "overall"),
]
SUMMARY_MEASUREMENTS = ["total_ops", "tps", "avg_ms", "p50_ms", "p90_ms", "p99_ms", "max_ms"]
TIMELINE_OUTCOMES = [item[1] for item in OUTCOMES]

EVAL_ROOT = Path(__file__).resolve().parents[1]
DEFAULT_RESULTS_ROOT = EVAL_ROOT / "results"
ANSIBLE_ROOT = EVAL_ROOT.parent / "deploy" / "ansible"


def post(url, **kwargs):
    return requests.post(url, **kwargs)


def run_playbooks(*playbooks, tag=None, **variables):
    command = ["ansible-playbook", *(f"playbooks/{playbook}" for playbook in playbooks)]
    if tag is not None:
        command += ["--tags", tag]
    for name, value in variables.items():
        command += ["--extra-vars", f"{name}={value}"]
    result = subprocess.run(command, cwd=ANSIBLE_ROOT, capture_output=True, text=True)
    if result.returncode != 0:
        raise RuntimeError(f"{' '.join(playbooks)} failed:\n{result.stdout}{result.stderr}")
    return result.stdout


def restart_cluster_from_snapshot(snapshot):
    run_playbooks("stop.yml", "snapshot-utils.yml", "deploy.yml", tag="all,restore", snapshot=snapshot)


def snapshot_names():
    listings = re.findall(r'"msg": "snapshots: (.*)"', run_playbooks("snapshot-utils.yml", tag="list"))
    return {name for listing in listings for name in listing.split()}


def print_header(headers):
    print(",".join(headers + MEASUREMENT_FIELDS))


def print_measurements(duration_in_sec, result):
    def part_to_csv(part):
        if part["totalOps"] == 0:
            return ",".join(["", "", "", "", "", ""])

        return ",".join(
            [
                str(part["totalOps"] / duration_in_sec),
                str(part["latency"]["avg"] / 1000.0),
                str(part["latency"]["p50"] / 1000.0),
                str(part["latency"]["p90"] / 1000.0),
                str(part["latency"]["p99"] / 1000.0),
                str(part["latency"]["max"] / 1000.0),
            ]
        )

    parts = ["success", "retryableFailure", "expectedFailure", "indeterminateOutcome"]
    print(",".join(part_to_csv(result["entries"][part]) for part in parts))


def to_iso8601_seconds(duration_in_sec):
    return f"PT{duration_in_sec}S"


def encode_form_data(raw):
    duration_fields = {"warmUp", "measure", "interval"}
    return {
        key: to_iso8601_seconds(value) if key in duration_fields else str(value)
        for key, value in raw.items()
    }


@dataclass(frozen=True)
class Param:
    """A benchmark request parameter, set by its flag, by --sweep, or by its default."""

    name: str  # request parameter, summary.csv column, and --sweep name
    label: str  # console column header
    type: type
    default: object = None  # None: no value unless set
    required: bool = True  # an unset required parameter is an error; an unset optional one is left out
    flag: str | None = ""  # "": derived from name, e.g. tableSize -> --table-size; None: no flag
    help: str | None = None
    choices: tuple | None = None

    def flag_name(self):
        if self.flag == "":
            return "--" + re.sub(r"([A-Z])", r"-\1", self.name).lower()
        return self.flag


def add_params(parser, params):
    """Add a flag for every request parameter that has one, and --sweep for all of them."""
    for param in params:
        if param.flag_name() is None:
            continue
        if param.type is bool:
            parser.add_argument(param.flag_name(), dest=param.name, action=argparse.BooleanOptionalAction,
                                default=None, help=param.help)
        else:
            parser.add_argument(param.flag_name(), dest=param.name, type=param.type, default=None,
                                choices=param.choices, help=param.help,
                                metavar=param.flag_name().removeprefix("--").replace("-", "_").upper())
    parser.add_argument(
        "--sweep",
        action="append",
        default=[],
        metavar="PARAM=VALUE1,VALUE2",
        help=f"sweep a benchmark request parameter ({', '.join(p.name for p in params)}); "
             "repeat for multiple dimensions",
    )


def add_result_arguments(parser):
    parser.add_argument("--exp-name", help="human-readable experiment name used in the result directory")
    parser.add_argument(
        "--results-root",
        default=str(DEFAULT_RESULTS_ROOT),
        help="root directory for structured experiment results",
    )


def resolve_params(parser, params, args):
    """Return {name: (label, values)} for every set parameter, taking a sweep, the flag, or the default in turn."""
    by_name = {param.name: param for param in params}
    swept = {}
    for spec in args.sweep:
        name, sep, raw_values = spec.partition("=")
        if not sep:
            parser.error(f"invalid sweep {spec!r}; expected PARAM=VALUE1,VALUE2")
        if name not in by_name:
            parser.error(f"unknown sweep parameter {name!r}; choose from {', '.join(by_name)}")
        if name in swept:
            parser.error(f"sweep parameter {name!r} was provided more than once")
        values = raw_values.split(",")
        if any(value == "" for value in values):
            parser.error(f"sweep parameter {name!r} must not contain empty values")
        try:
            swept[name] = [_parse_value(by_name[name], value) for value in values]
        except ValueError as exc:
            parser.error(f"sweep parameter {name!r}: {exc}")

    options = {}
    for param in params:
        flag_value = getattr(args, param.name, None)
        if param.name in swept and flag_value is not None:
            parser.error(f"{param.flag_name()} and --sweep {param.name}=... must not both be given")
        if param.name in swept:
            values = swept[param.name]
        elif flag_value is not None:
            values = [flag_value]
        elif param.default is not None:
            values = [param.default]
        elif param.required:
            parser.error(f"{param.flag_name() or param.name} or --sweep {param.name}=... is required")
        else:
            continue
        options[param.name] = (param.label, values)
    return options


def expand_options(options):
    names = list(options)
    value_seqs = [options[name][1] for name in names]
    return [dict(zip(names, config)) for config in itertools.product(*value_seqs)]


def _parse_value(param, raw):
    if param.type is bool:
        normalized = raw.lower()
        if normalized not in {"true", "false"}:
            raise ValueError(f"expected true or false, got {raw!r}")
        return normalized == "true"
    value = param.type(raw)
    if param.choices is not None and value not in param.choices:
        raise ValueError(f"{value!r} is not one of {', '.join(map(str, param.choices))}")
    return value


class _Tee:
    def __init__(self, terminal, log):
        self.terminal = terminal
        self.log = log

    def write(self, text):
        self.terminal.write(text)
        self.log.write(text)
        return len(text)

    def flush(self):
        self.terminal.flush()
        self.log.flush()

    def isatty(self):
        return self.terminal.isatty()


class ExperimentResults:
    def __init__(self, directory, parameter_names):
        self.directory = directory
        self.parameter_names = parameter_names
        self.runs_path = directory / "runs.jsonl"
        self.summary_path = directory / "summary.csv"
        self.timeline_path = directory / "timeline.csv"
        self.console_path = directory / "console.log"
        self.runs_path.touch()
        self.console_path.touch()
        self._write_csv_header(self.summary_path, self._summary_fields())
        self._write_csv_header(self.timeline_path, self._timeline_fields())

    @classmethod
    def create(cls, module, name, options, results_root):
        now = datetime.now().astimezone()
        experiment_name = name or default_experiment_name(module.split(".")[-2], options)
        slug = _slugify(experiment_name)
        day_directory = Path(results_root).expanduser().resolve() / now.date().isoformat()
        day_directory.mkdir(parents=True, exist_ok=True)
        stem = f"{now:%H%M%S}_{slug}"
        directory = day_directory / stem
        suffix = 2
        while True:
            try:
                directory.mkdir()
                break
            except FileExistsError:
                directory = day_directory / f"{stem}-{suffix}"
                suffix += 1

        command = shlex.join(["uv", "run", "python", "-m", module, *sys.argv[1:]])
        revision = _git_revision()
        (directory / "command.txt").write_text(
            f"{command}\ngit: {revision}\n",
            encoding="utf-8",
        )
        return cls(directory, list(options))

    @contextlib.contextmanager
    def capture_console(self):
        with self.console_path.open("a", encoding="utf-8", buffering=1) as log:
            with contextlib.redirect_stdout(_Tee(sys.stdout, log)), contextlib.redirect_stderr(
                    _Tee(sys.stderr, log)):
                yield

    def record_run(self, run_index, started_at, finished_at, status, request, http_status=None,
            response=None, error=None, response_text=None):
        record = {
            "runIndex": run_index,
            "startedAt": started_at,
            "finishedAt": finished_at,
            "status": status,
            "request": request,
            "httpStatus": http_status,
            "response": response,
        }
        if error is not None:
            record["error"] = error
        if response_text is not None:
            record["responseText"] = response_text
        with self.runs_path.open("a", encoding="utf-8") as output:
            json.dump(record, output, separators=(",", ":"), ensure_ascii=False)
            output.write("\n")
            output.flush()

        self._append_summary(run_index, started_at, finished_at, status, request, response)
        if isinstance(response, dict):
            self._append_timeline(run_index, response)

    def _append_summary(self, run_index, started_at, finished_at, status, request, response):
        row = {
            "run_index": run_index,
            "status": status,
            "started_at": started_at,
            "finished_at": finished_at,
            "total_run_time_sec": response.get("totalRunTimeInSec") if isinstance(response, dict) else None,
        }
        row.update({name: request.get(name) for name in self.parameter_names})
        entries = response.get("entries") if isinstance(response, dict) else None
        if entries is not None:
            measure = float(request["measure"])
            for prefix, response_name in OUTCOMES:
                part = entries[response_name]
                total_ops = part["totalOps"]
                row[f"{prefix}_total_ops"] = total_ops
                row[f"{prefix}_tps"] = total_ops / measure
                latency = part.get("latency") or {}
                for percentile in ["avg", "p50", "p90", "p99", "max"]:
                    row[f"{prefix}_{percentile}_ms"] = (
                        latency.get(percentile) / 1000.0
                        if total_ops and latency.get(percentile) is not None else ""
                    )
        self._append_csv(self.summary_path, self._summary_fields(), row)

    def _append_timeline(self, run_index, response):
        timeline = response.get("throughputTimeline")
        if timeline is None:
            return
        interval = timeline["intervalInSec"]
        for bucket_index, overall in enumerate(timeline["overall"]):
            row = {
                "run_index": run_index,
                "bucket_index": bucket_index,
                "start_sec": bucket_index * interval,
                "end_sec": (bucket_index + 1) * interval,
                "overall": overall,
            }
            for outcome in TIMELINE_OUTCOMES[:-1]:
                row[outcome] = timeline[outcome][bucket_index]
            self._append_csv(self.timeline_path, self._timeline_fields(), row)

    def append_traceback(self):
        with self.console_path.open("a", encoding="utf-8") as output:
            traceback.print_exc(file=output)

    def _summary_fields(self):
        fields = ["run_index", "status", "started_at", "finished_at", "total_run_time_sec"]
        fields.extend(self.parameter_names)
        fields.extend(
            f"{prefix}_{measurement}"
            for prefix, _ in OUTCOMES
            for measurement in SUMMARY_MEASUREMENTS
        )
        return fields

    @staticmethod
    def _timeline_fields():
        return ["run_index", "bucket_index", "start_sec", "end_sec", *TIMELINE_OUTCOMES]

    @staticmethod
    def _write_csv_header(path, fields):
        with path.open("w", encoding="utf-8", newline="") as output:
            csv.DictWriter(output, fieldnames=fields).writeheader()

    @staticmethod
    def _append_csv(path, fields, row):
        with path.open("a", encoding="utf-8", newline="") as output:
            csv.DictWriter(output, fieldnames=fields).writerow(row)
            output.flush()


def default_experiment_name(workload, options):
    mode_values = options.get("mode", (None, []))[1]
    mode = str(mode_values[0]).lower() if len(mode_values) == 1 else "mixed"
    swept = [name for name, (_, values) in options.items() if len(values) > 1]
    suffix = "-sweep-" + "-".join(swept) if swept else ""
    return f"{workload}-{mode}{suffix}"


def _slugify(value):
    slug = re.sub(r"[^A-Za-z0-9._-]+", "-", value.strip()).strip("-.").lower()
    return slug or "experiment"


def _git_revision():
    try:
        commit = subprocess.run(
            ["git", "rev-parse", "--short", "HEAD"],
            cwd=EVAL_ROOT,
            check=True,
            capture_output=True,
            text=True,
        ).stdout.strip()
        dirty = subprocess.run(
            ["git", "status", "--porcelain"],
            cwd=EVAL_ROOT,
            check=True,
            capture_output=True,
            text=True,
        ).stdout
        return commit + ("-dirty" if dirty else "")
    except (OSError, subprocess.CalledProcessError):
        return "unknown"


def _now():
    return datetime.now().astimezone().isoformat()


def run_benchmark_set(url, options, before_run=None, results=None, dry=False):
    names = list(options)
    aliases = [options[name][0] for name in names]
    configurations = expand_options(options)

    print_header(aliases)
    for run_index, args in enumerate(configurations):
        data = encode_form_data(args)

        if dry:
            print("DRY-RUN " + json.dumps(data, sort_keys=True))
            continue

        started_at = _now()
        response = None
        json_result = None
        recorded = False
        try:
            if before_run is not None and before_run(args) is False:
                raise RuntimeError("before_run failed")
            response = post(url, data=data)
            try:
                json_result = response.json()
            except requests.exceptions.JSONDecodeError as exc:
                raise RuntimeError(
                    f"{url} returned non-JSON response ({response.status_code}): {response.text[:500]}"
                ) from exc
            if not isinstance(json_result, dict):
                raise RuntimeError(
                    f"{url} returned JSON {type(json_result).__name__}; expected an object"
                )

            warning = json_result.get("warning")
            failed = response.status_code != 200 or warning is not None
            if results is not None:
                results.record_run(
                    run_index, started_at, _now(), "failed" if failed else "success", args,
                    http_status=response.status_code, response=json_result,
                )
                recorded = True

            if response.status_code != 200:
                detail = warning if warning else json.dumps(json_result)
                raise RuntimeError(f"{url} failed with HTTP {response.status_code}: {detail}")
            if warning:
                raise RuntimeError(f"{url} reported a benchmark warning: {warning}")
        except Exception as exc:
            if results is not None and not recorded:
                results.record_run(
                    run_index, started_at, _now(), "failed", args,
                    http_status=response.status_code if response is not None else None,
                    response=json_result,
                    error=str(exc),
                    response_text=(
                        response.text if response is not None and json_result is None else None
                    ),
                )
            if isinstance(exc, requests.RequestException):
                raise RuntimeError(f"{url} request failed: {exc}") from exc
            raise

        print(",".join([data[key] for key in names]), end=",")
        print_measurements(float(args["measure"]), json_result)


def run_experiment(module, url, options, before_run, execute, name, results_root):
    if not execute:
        run_benchmark_set(url, options, before_run=before_run, dry=True)
        return None

    results = ExperimentResults.create(module, name, options, results_root)
    try:
        with results.capture_console():
            print(f"Results: {results.directory}")
            run_benchmark_set(url, options, before_run=before_run, results=results)
    except Exception:
        results.append_traceback()
        raise
    return results.directory


def retry_once(func):
    @functools.wraps(func)
    def wrapper(*args, **kwargs):
        result = func(*args, **kwargs)
        if result is not False:
            return result

        print("First attempt failed; retrying once without restarting services.")
        time.sleep(1)
        result = func(*args, **kwargs)
        if result is False:
            raise RuntimeError(f"{func.__name__} failed twice")
        return result

    return wrapper
