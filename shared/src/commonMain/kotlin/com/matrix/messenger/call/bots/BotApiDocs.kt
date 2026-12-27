package com.matrix.messenger.call.bots

/**
 * The schema and the documentation of the local API of the bot.
 *
 * The API is small, but a bot program must know it exactly: the schema is
 * served as OpenAPI (so an editor can complete the calls) and the page lists
 * the endpoints with an example for each of them.
 */
internal object BotApiDocs {

    /** The OpenAPI schema of the local API (JSON). */
    fun openApiJson(): String = SCHEMA

    /** The documentation page of the local API (HTML). */
    fun docsHtml(): String = HTML

    private val SCHEMA = """{
  "openapi": "3.0.3",
  "info": {
    "title": "MatrixTalk local bot API",
    "version": "1.0.0",
    "description": "The local Matrix API of the bot: the client works as the bot and answers the requests of the bot program on the loopback interface."
  },
  "servers": [{"url": "http://127.0.0.1:18080"}],
  "security": [{"bearerAuth": []}],
  "components": {
    "securitySchemes": {
      "bearerAuth": {"type": "http", "scheme": "bearer"}
    },
    "schemas": {
      "MessageContent": {
        "type": "object",
        "properties": {
          "msgtype": {"type": "string", "example": "m.text"},
          "body": {"type": "string"},
          "url": {"type": "string", "description": "The media that is already uploaded (mxc://)"},
          "mime_type": {"type": "string"}
        }
      },
      "ReactionContent": {
        "type": "object",
        "properties": {
          "m.relates_to": {
            "type": "object",
            "properties": {
              "rel_type": {"type": "string", "example": "m.annotation"},
              "event_id": {"type": "string"},
              "key": {"type": "string", "example": "\\u2764\\ufe0f"}
            }
          }
        }
      },
      "InviteContent": {
        "type": "object",
        "properties": {"user_id": {"type": "string"}}
      }
    }
  },
  "paths": {
    "/_matrix/client/v3/account/whoami": {
      "get": {
        "summary": "The user id of the bot",
        "responses": {"200": {"description": "The user id of the bot"}}
      }
    },
    "/_matrix/client/v3/joined_rooms": {
      "get": {
        "summary": "The rooms the bot is in",
        "responses": {"200": {"description": "The ids of the rooms"}}
      }
    },
    "/_matrix/client/v3/rooms": {
      "get": {
        "summary": "The rooms of the bot with their name and topic",
        "responses": {"200": {"description": "The rooms of the bot"}}
      }
    },
    "/_matrix/client/v3/rooms/{roomId}/members": {
      "get": {
        "summary": "The members of a room",
        "parameters": [
          {"name": "roomId", "in": "path", "required": true, "schema": {"type": "string"}}
        ],
        "responses": {"200": {"description": "The members of the room"}}
      }
    },
    "/_matrix/client/v3/rooms/{roomId}/messages": {
      "get": {
        "summary": "The messages of a room",
        "parameters": [
          {"name": "roomId", "in": "path", "required": true, "schema": {"type": "string"}},
          {"name": "limit", "in": "query", "schema": {"type": "integer", "default": 50}}
        ],
        "responses": {"200": {"description": "The messages of the room"}}
      }
    },
    "/_matrix/client/v3/rooms/{roomId}/send/m.room.message/{txnId}": {
      "post": {
        "summary": "Sends a message (as text or as media)",
        "parameters": [
          {"name": "roomId", "in": "path", "required": true, "schema": {"type": "string"}},
          {"name": "txnId", "in": "path", "required": true, "schema": {"type": "string"}}
        ],
        "requestBody": {
          "required": true,
          "content": {"application/json": {"schema": {"${'$'}ref": "#/components/schemas/MessageContent"}}}
        },
        "responses": {"200": {"description": "The id of the message"}}
      },
      "put": {
        "summary": "Edits a message",
        "parameters": [
          {"name": "roomId", "in": "path", "required": true, "schema": {"type": "string"}},
          {"name": "txnId", "in": "path", "required": true, "schema": {"type": "string"}}
        ],
        "requestBody": {
          "required": true,
          "content": {
            "application/json": {
              "schema": {
                "type": "object",
                "properties": {
                  "event_id": {"type": "string"},
                  "body": {"type": "string"},
                  "m.new_content": {"type": "object"}
                }
              }
            }
          }
        },
        "responses": {"200": {"description": "The id of the edited message"}}
      }
    },
    "/_matrix/client/v3/rooms/{roomId}/send/m.reaction/{txnId}": {
      "put": {
        "summary": "Reacts to a message",
        "parameters": [
          {"name": "roomId", "in": "path", "required": true, "schema": {"type": "string"}},
          {"name": "txnId", "in": "path", "required": true, "schema": {"type": "string"}}
        ],
        "requestBody": {
          "required": true,
          "content": {"application/json": {"schema": {"${'$'}ref": "#/components/schemas/ReactionContent"}}}
        },
        "responses": {"200": {"description": "The id of the message"}}
      }
    },
    "/_matrix/client/v3/rooms/{roomId}/event/{eventId}": {
      "delete": {
        "summary": "Deletes a message",
        "parameters": [
          {"name": "roomId", "in": "path", "required": true, "schema": {"type": "string"}},
          {"name": "eventId", "in": "path", "required": true, "schema": {"type": "string"}}
        ],
        "responses": {"200": {"description": "The id of the deleted message"}}
      }
    },
    "/_matrix/client/v3/rooms/{roomId}/invite": {
      "post": {
        "summary": "Invites a user into a room",
        "parameters": [
          {"name": "roomId", "in": "path", "required": true, "schema": {"type": "string"}}
        ],
        "requestBody": {
          "required": true,
          "content": {"application/json": {"schema": {"${'$'}ref": "#/components/schemas/InviteContent"}}}
        },
        "responses": {"200": {"description": "The room the user was invited to"}}
      }
    },
    "/_matrix/client/v3/sync": {
      "get": {
        "summary": "The simplified sync of the bot",
        "parameters": [
          {"name": "since", "in": "query", "schema": {"type": "integer"}}
        ],
        "responses": {"200": {"description": "The new events of the rooms"}}
      }
    },
    "/_matrix/local/bot/events": {
      "get": {
        "summary": "The events of the bot as a stream (Server-Sent Events)",
        "description": "The stream sends the new messages, edits, deletions and reactions.",
        "responses": {"200": {"description": "The stream of the events"}}
      }
    },
    "/_matrix/app/v1/transactions": {
      "get": {
        "summary": "The transactions of the Application Service API",
        "parameters": [
          {"name": "since", "in": "query", "schema": {"type": "integer"}},
          {"name": "timeout", "in": "query", "schema": {"type": "integer"}}
        ],
        "responses": {"200": {"description": "The events of the transactions"}}
      }
    }
  }
}"""

    private val HTML = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>MatrixTalk local bot API</title>
<style>
body { font-family: system-ui, sans-serif; margin: 2rem auto; max-width: 52rem; color: #202020; }
code, pre { background: #f4f4f6; border-radius: 4px; padding: 0.1rem 0.3rem; }
pre { padding: 0.8rem; overflow-x: auto; }
h2 { margin-top: 2rem; }
</style>
</head>
<body>
<h1>MatrixTalk local bot API</h1>
<p>The client works as the bot and answers the requests of the bot program on the loopback
interface. Every request needs the token of the settings of the bot in the
<code>Authorization</code> header.</p>
<h2>Endpoints</h2>
<table>
<tr><th>Method</th><th>Path</th><th>What it does</th></tr>
<tr><td>GET</td><td>/_matrix/client/v3/account/whoami</td><td>the user id of the bot</td></tr>
<tr><td>GET</td><td>/_matrix/client/v3/joined_rooms</td><td>the rooms the bot is in</td></tr>
<tr><td>GET</td><td>/_matrix/client/v3/rooms</td><td>the rooms with their name and topic</td></tr>
<tr><td>GET</td><td>/_matrix/client/v3/rooms/{roomId}/members</td><td>the members of a room</td></tr>
<tr><td>GET</td><td>/_matrix/client/v3/rooms/{roomId}/messages</td><td>the messages of a room</td></tr>
<tr><td>POST</td><td>/_matrix/client/v3/rooms/{roomId}/send/m.room.message/{txnId}</td><td>sends a message (text or media)</td></tr>
<tr><td>PUT</td><td>/_matrix/client/v3/rooms/{roomId}/send/m.room.message/{txnId}</td><td>edits a message</td></tr>
<tr><td>PUT</td><td>/_matrix/client/v3/rooms/{roomId}/send/m.reaction/{txnId}</td><td>reacts to a message</td></tr>
<tr><td>DELETE</td><td>/_matrix/client/v3/rooms/{roomId}/event/{eventId}</td><td>deletes a message</td></tr>
<tr><td>POST</td><td>/_matrix/client/v3/rooms/{roomId}/invite</td><td>invites a user into a room</td></tr>
<tr><td>GET</td><td>/_matrix/client/v3/sync</td><td>the simplified sync of the bot</td></tr>
<tr><td>GET</td><td>/_matrix/local/bot/events</td><td>the events as a stream (SSE)</td></tr>
<tr><td>GET</td><td>/_matrix/app/v1/transactions</td><td>the transactions of the Application Service API</td></tr>
</table>
<h2>Examples</h2>
<pre>curl -H "Authorization: Bearer ${'$'}TOKEN" http://127.0.0.1:18080/_matrix/client/v3/joined_rooms
curl -H "Authorization: Bearer ${'$'}TOKEN" -X POST \
  -d '{"body":"hello"}' \
  http://127.0.0.1:18080/_matrix/client/v3/rooms/ROOM/send/m.room.message/txn1
curl -N -H "Authorization: Bearer ${'$'}TOKEN" http://127.0.0.1:18080/_matrix/local/bot/events</pre>
<h2>Schema</h2>
<p><a href="/_matrix/local/bot/openapi.json">The OpenAPI schema of the API (JSON)</a></p>
</body>
</html>"""
}
