# Wishkeep assistant relay

This is a working, private AI relay for the Android app's **Ask AI** screen. It accepts a question, optionally supplies the player's selected wish summary or enhancement calculation to read-only model tools, and returns a text answer with source links. There are no canned substitute answers. A configured model account and an HTTPS deployment are required before the app can answer questions.

No API key has been included or tested against a live account. No server has been deployed. The calculator and wish tracker continue to work without this service.

## Run locally

Requires Node.js 20.6 or newer; the included Dockerfile uses Node.js 22. There are no npm runtime dependencies.

1. Copy **.env.example** to a private **.env** file.
2. Set **OPENAI_API_KEY** to a key from the API project you intend to use.
3. Set **OPENAI_MODEL** to a Responses-compatible model available to that project. The example names **gpt-6.2-sol**, which the current official guide lists for complex work at lower cost than Astra; check your project's model access and costs before enabling it.
4. Generate a separate app access token:

       node -e "console.log(require('crypto').randomBytes(32).toString('hex'))"

5. Put that generated value in **WISHKEEP_ACCESS_TOKEN**. This token goes into the app; the OpenAI key stays on the server.
6. Start the relay:

       node --env-file=.env server.mjs

The process binds to 127.0.0.1:8080 by default. GET /health returns only a readiness flag. It checks configuration presence, not whether the provider key or model can actually be used.

## Connect the Android app

Deploy the relay behind an HTTPS endpoint with a valid certificate. The included Dockerfile can be used on a host you control; configure environment variables through that host's private secret settings. Point its health check at /health and route the public /chat path to the relay's /chat.

In **Wishkeep → Ask AI → Connection**, enter:

- **Service URL:** your HTTPS relay URL, for example https://your-relay.example/chat. A root URL is normalized to /chat.
- **Access token:** the separate WISHKEEP_ACCESS_TOKEN.

Do not put OPENAI_API_KEY in the app or APK. Changing the server address requires a token; leaving the token blank while retaining the same address keeps the saved token.

The server starts no conversations automatically. Only a user pressing Send in the app initiates a paid model request. No free service or unlimited quota is bundled. Provider usage and optional search may have charges according to the connected API account.

## Agent tools and fresh information

The Responses API function loop exposes two read-only tools:

| Tool | Data it can return |
| --- | --- |
| get_wish_summary | The optional counts and pity summary attached to this question; no UID or history token |
| get_enhancement_plan | The optional offline calculator result attached to this question |

Absent context is returned as unavailable. The assistant is instructed to ask for missing information instead of pretending to read the player's game. It cannot read the actual inventory, resin, live quest state, or team configuration.

Set ENABLE_WEB_SEARCH=true if you want the model to research current banners, events, codes and recent mechanics using the provider's web_search tool. It is off by default. The selected model must support it. Without search, the assistant is instructed to disclose that it cannot verify current facts. Search answers include HTTPS citation URLs and optional text offsets; the app renders those links without interpreting HTML. Generated answers can still be wrong.

## Data and request controls

- Provider credentials remain in server environment variables.
- The Android app separately encrypts the relay credential and saved conversation with Android Keystore-backed AES-GCM.
- The server is stateless. It does not write prompts or conversations to disk, and does not log request bodies, tokens or provider errors.
- Conversation history is supplied with each question. Only explicitly attached summary/plan fields are accepted; arbitrary context fields and identifiers are dropped.
- Requests to the provider use store:false; that does not override the provider's other retention or abuse-monitoring policies.
- In-memory defaults are 30 requests per rolling hour, 120 per rolling day, and 2 concurrent requests per relay. They reset on process restart and are not a substitute for account-level provider spending limits.
- Requests are limited to 64 KiB, 16 messages and 24,000 total text characters. Native history keeps at most 20 messages; the request carries at most 12 recent messages.
- Replies are limited to 128 KiB on both the relay and Android, including the answer, citation titles, URLs and JSON encoding. This accommodates multilingual text while keeping response memory bounded.
- The tool loop is limited to three provider calls; output tokens and provider timeout are bounded. When web search is enabled, each response also sets `max_tool_calls=2`, allowing at most six hosted tool calls across the three rounds. A provider request limit alone does not bound hosted tools inside a response.
- TLS redirects are rejected by the app and provider client. The relay forwards requests only to the fixed OpenAI Responses endpoint.
- There are no game-modifying tools, purchases, file execution tools, or arbitrary external fetch tools.

This service is intended for one owner's private app token. Public multi-user distribution needs per-user authentication, durable quotas, revocation and operational monitoring. Never publish its .env or app access token.

Disconnecting the assistant removes the relay credential but retains encrypted chat history. **Clear chat** erases that conversation. Neither action removes the game's wish archive.

## Protocol

POST /chat, Content-Type: application/json, Authorization: Bearer followed by the private app token:

    {
      "messages": [{ "role": "user", "content": "Explain my attached enhancement plan." }],
      "context": {
        "enhancementPlan": {
          "kind": "character",
          "title": "Character upgrade",
          "fromLevel": 80,
          "toLevel": 90,
          "remainingMora": 100000,
          "resources": [],
          "notes": []
        }
      }
    }

Success:

    {
      "answer": "A plain-text answer from the configured model.",
      "sources": [{ "title": "Source title", "url": "https://example.com", "start": 4, "end": 7 }]
    }

The example numbers and answer above are protocol fixtures, not real enhancement costs. Error responses have an error field and a non-200 status; they are never presented as model answers.

## Tests

    npm test

The Node tests mock the provider and exercise authentication, request budgets, concurrency, context filtering, function calls, source validation, and error handling. They make no model request and incur no API charges. The file test/AiProtocolTests.java separately exercises the Android JSON boundaries with the same desktop org.json test dependency used by the main project. Native Keystore persistence and actual Android networking still require device validation.

## Primary documentation

- [OpenAI developer quickstart](https://developers.openai.com/api/docs/quickstart)
- [Current model guide](https://developers.openai.com/api/docs/guides/latest-model)
- [Responses function calling](https://developers.openai.com/api/docs/guides/function-calling)
- [Responses web search and citations](https://developers.openai.com/api/docs/guides/tools-web-search)
- [API key safety](https://help.openai.com/en/articles/5112595-best-practices-for-api-key-safety)
