# Contributing

## Add shortcuts for an app

A shortcut opens one place in an app: a live channel, or anything else that has a link. Everyone with that app is then offered it when they hold the middle button on the app. You don't need to write any code, just one file.

1. Create `app/src/main/assets/shortcuts/PACKAGE.json`, named after the app's Android TV package. That's the `id=` part of its Google Play address. If the file is already there, add to it.
2. Add your shortcuts:

```json
{
  "app": "World News",
  "shortcuts": [
    {
      "id": "world-news-weather",
      "name": "Weather",
      "link": "https://news.example/weather"
    }
  ]
}
```

3. Run `./gradlew testDebugUnitTest`, which checks the file for mistakes.
4. Install it on a TV and open every shortcut you added. Say in your pull request which TV you used, and what opened. An app can ignore a link and open its own home page, so this is the only way to know.

Links are always opened in the app the file is named after, never in a browser or another app.

### What a shortcut can have

| | |
|---|---|
| `id` | Lowercase words joined by dashes, different from every other shortcut. It's what gets saved on people's TVs, so never change it. |
| `name` | What the card says. It also appears away from its app, so "World News Live" is better than "Live". |
| `link` | Where it goes. The address of the same page on the service's own website often works. |
| `live` | `true` for a live channel, which gives it the red card. |
| `onlyIn` | The countries it works in, if it's blocked elsewhere. It isn't offered to anyone else. Leave it out if it works everywhere. |
| `variants` | Versions for different languages or countries, instead of `link`. See below. |
| `leads` | Times when it goes first in the top carousel, if someone has put it there: `[{ "days": ["SUNDAY"], "from": "17:00", "to": "19:00" }]`. Without `days` it's every day, and without `to` it's until midnight. |
| `starter` | `true` puts it on a new home screen without being asked. Please leave this out. |

Countries are two-letter codes like `NZ`. Languages are two-letter codes like `es`.

### Different languages and countries

If a shortcut comes in several versions, list them as `variants`. After choosing the shortcut, people are asked which one they want. The ones that suit their country and language come first, but they can choose any.

```json
{
  "id": "world-news-live",
  "name": "World News Live",
  "live": true,
  "variants": [
    { "id": "us", "name": "US", "countries": ["US"], "languages": ["en"], "link": "https://news.example/live/us" },
    { "id": "es", "name": "Español", "languages": ["es"], "link": "https://news.example/live/es" }
  ]
}
```

`countries` and `languages` say who a variant is meant for. To hide one where it doesn't work, give it `onlyIn` as well.

## Add a streaming service

Add it to `SERVICES` in `Services.kt`, with its TMDB provider id and its Android TV package.

## Everything else

Bug reports are welcome, especially from outside New Zealand. Never commit keys: they belong in `local.properties`, which git ignores.
