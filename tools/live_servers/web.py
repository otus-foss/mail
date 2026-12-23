"""HTTP calls the live-server harness makes to the servers it starts. Standard library only."""

from __future__ import annotations

import base64
import json
import time
import urllib.error
import urllib.request


def call(
    url: str,
    login: tuple[str, str] | None = None,
    body: object = None,
    method: str | None = None,
    headers: dict[str, str] | None = None,
) -> tuple[int, bytes]:
    """One request, giving the status and body also when the server refuses it."""
    data = json.dumps(body).encode() if body is not None else None
    sent = {"Content-Type": "application/json", **(headers or {})}
    if login:
        sent["Authorization"] = "Basic " + base64.b64encode(":".join(login).encode()).decode()
    request = urllib.request.Request(url, data=data, headers=sent, method=method)
    try:
        with urllib.request.urlopen(request, timeout=30) as reply:
            return reply.status, reply.read()
    except urllib.error.HTTPError as error:
        return error.code, error.read()


def wait_for(url: str, seconds: float = 90) -> None:
    """Returns once [url] answers at all, such as with 401."""
    end = time.monotonic() + seconds
    while True:
        try:
            call(url)
            return
        except OSError:
            if time.monotonic() > end:
                raise
            time.sleep(1)


def jmap(api: str, login: tuple[str, str], using: list[str], calls: list) -> list:
    """The method responses of one JMAP request; a failed call or object stops the run."""
    status, body = call(api, login, {"using": using, "methodCalls": calls})
    if status != 200:
        raise RuntimeError(f"{api} answered {status}: {body[:500]!r}")
    responses = json.loads(body)["methodResponses"]
    refused = ("notCreated", "notUpdated", "notDestroyed")
    for name, result, _ in responses:
        if name == "error" or any(result.get(key) for key in refused):
            raise RuntimeError(f"{name} failed: {json.dumps(result)[:800]}")
    return responses
