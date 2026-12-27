package com.matrix.messenger.call.bots

/**
 * One example of a bot program.
 *
 * The templates show how a program talks to the local API of the bot: they
 * read the events as a stream and answer in the chat. The user copies the code
 * (or saves it on the disk) and runs it with the token of the bot.
 */
data class BotTemplate(
    /** The id of the template (the name of the file). */
    val id: String,
    /** The name of the template. */
    val name: String,
    /** What the template does. */
    val description: String,
    /** The name of the file the code is saved as. */
    val fileName: String,
    /** The program of the bot. */
    val code: String,
)

/** The examples of bots the app ships with. */
internal val botTemplates: List<BotTemplate> = listOf(
    BotTemplate(
        id = "echo",
        name = "Echo bot",
        description = "Repeats every message of the chat.",
        fileName = "echo_bot.py",
        code = ECHO_BOT,
    ),
    BotTemplate(
        id = "react",
        name = "Reaction bot",
        description = "Reacts to every message with a thumbs up.",
        fileName = "reaction_bot.py",
        code = REACTION_BOT,
    ),
    BotTemplate(
        id = "transactions",
        name = "Transaction bot",
        description = "Reads the transactions of the Application Service API instead of the stream.",
        fileName = "transaction_bot.py",
        code = TRANSACTION_BOT,
    ),
)

private const val ECHO_BOT = """#!/usr/bin/env python3
# Echo bot: repeats every message of the chat.
import json
import os
import urllib.request

API = os.environ.get("MATRIXTALK_BOT_API", "http://127.0.0.1:18080")
TOKEN = os.environ.get("MATRIXTALK_BOT_TOKEN", "")


def request(path, payload=None, method="POST"):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(
        API + path, data=data, method=method,
        headers={"Authorization": "Bearer " + TOKEN, "Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req) as response:
        return json.loads(response.read().decode() or "{}")


def events():
    # The events of the bot as a stream (Server-Sent Events).
    req = urllib.request.Request(
        API + "/_matrix/local/bot/events",
        headers={"Authorization": "Bearer " + TOKEN},
    )
    with urllib.request.urlopen(req) as response:
        for line in response:
            line = line.decode().strip()
            if line.startswith("data: "):
                yield json.loads(line[6:])


for payload in events():
    event = payload.get("event", {})
    content = event.get("content", {})
    if content.get("msgtype") != "m.text":
        continue
    body = content.get("body", "")
    room = payload.get("room_id", "")
    if not room or not body:
        continue
    request(
        "/_matrix/client/v3/rooms/{}/send/m.room.message/tx1".format(room),
        {"body": body},
    )
"""

private const val REACTION_BOT = """#!/usr/bin/env python3
# Reaction bot: reacts to every message with a thumbs up.
import json
import os
import urllib.request

API = os.environ.get("MATRIXTALK_BOT_API", "http://127.0.0.1:18080")
TOKEN = os.environ.get("MATRIXTALK_BOT_TOKEN", "")


def request(path, payload=None, method="POST"):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(
        API + path, data=data, method=method,
        headers={"Authorization": "Bearer " + TOKEN, "Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req) as response:
        return json.loads(response.read().decode() or "{}")


def events():
    req = urllib.request.Request(
        API + "/_matrix/local/bot/events",
        headers={"Authorization": "Bearer " + TOKEN},
    )
    with urllib.request.urlopen(req) as response:
        for line in response:
            line = line.decode().strip()
            if line.startswith("data: "):
                yield json.loads(line[6:])


for payload in events():
    event = payload.get("event", {})
    content = event.get("content", {})
    if content.get("msgtype") != "m.text":
        continue
    room = payload.get("room_id", "")
    event_id = event.get("event_id", "")
    if not room or not event_id:
        continue
    request(
        "/_matrix/client/v3/rooms/{}/send/m.reaction/tx1".format(room),
        {"m.relates_to": {"rel_type": "m.annotation", "event_id": event_id, "key": "\\u{1F44D}"}},
        method="PUT",
    )
"""

private const val TRANSACTION_BOT = """#!/usr/bin/env python3
# Transaction bot: reads the transactions of the Application Service API.
import json
import os
import urllib.parse
import urllib.request

API = os.environ.get("MATRIXTALK_BOT_API", "http://127.0.0.1:18080")
TOKEN = os.environ.get("MATRIXTALK_BOT_TOKEN", "")


def transactions(since):
    query = urllib.parse.urlencode({"since": since, "timeout": 30000})
    req = urllib.request.Request(
        API + "/_matrix/app/v1/transactions?" + query,
        headers={"Authorization": "Bearer " + TOKEN},
    )
    with urllib.request.urlopen(req) as response:
        body = json.loads(response.read().decode() or "{}")
        return body.get("events", []), int(body.get("next_batch", since) or since)


since = 0
while True:
    events, since = transactions(since)
    for event in events:
        content = event.get("content", {})
        if content.get("msgtype") != "m.text":
            continue
        print("{} said: {}".format(event.get("sender", "?"), content.get("body", "")))
"""
