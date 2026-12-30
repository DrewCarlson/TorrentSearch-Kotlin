# TorrentSearch Kotlin

![Maven Central](https://img.shields.io/maven-central/v/org.drewcarlson/torrentsearch-jvm?label=maven&color=blue)
![](https://github.com/DrewCarlson/TorrentSearch-Kotlin/workflows/Jvm/badge.svg)
![](https://github.com/DrewCarlson/TorrentSearch-Kotlin/workflows/Js/badge.svg)
![](https://github.com/DrewCarlson/TorrentSearch-Kotlin/workflows/Native/badge.svg)

Multiplatform Torrent and NZB Provider API client written in Kotlin.

## About

TorrentSearch-Kotlin enables you to query multiple torrent & NZB providers in one request and handle all the results.

| Name | Protocol | Searches by | Newest entries | Enabled by default |
|---|---|---|---|---|
| `PirateBay` | Torrent | text or IMDB id | the last hours, one page | yes |
| `yts` | Torrent | text or IMDB id, only movies | yes | yes |
| `eztv` | Torrent | IMDB id, only shows | yes | yes |
| `1337x` | Torrent | text, results have to be resolved | yes, by category | yes |
| `nyaa` | Torrent | text | yes | no |
| `libre` | Torrent | text or id, a few free movies without any request | no | no |
| [Newznab](src/commonMain/kotlin/providers/NewznabSites.kt) | Usenet | 18 sites including NZBgeek | yes | no |
| [Torznab and related feeds](src/commonMain/kotlin/providers/TorznabSites.kt) | Torrent | 27 sites plus AniBT's RSS feeds | yes | no |
| [UNIT3D](src/commonMain/kotlin/providers/Unit3dSites.kt) | Torrent | 86 sites with tracker-specific categories | yes | no |
| [NexusPHP JSON and HTML](src/commonMain/kotlin/providers/NexusJsonSites.kt) | Torrent | 32 sites with separate API and HTML routes | yes | no |
| [NexusPHP HTML](src/commonMain/kotlin/providers/NexusHtmlSites.kt) | Torrent | 41 sites, text and site-specific IMDb support | yes | no |
| [NexusPHP variants](src/commonMain/kotlin/providers/NexusFormSites.kt) | Torrent | 29 sites with form or cookie login | yes | no |
| [Gazelle](src/commonMain/kotlin/providers/GazelleSites.kt) | Torrent | 11 sites with grouped or flat results | yes | no |
| [Luminance](src/commonMain/kotlin/providers/LuminanceSites.kt) | Torrent | 6 sites with advanced search | yes | no |
| [TSUE](src/commonMain/kotlin/providers/TsueSites.kt) | Torrent | 10 sites with keyword search | yes | no |
| [AvistaZ](src/commonMain/kotlin/providers/AvistaZSites.kt) | Torrent | 5 sites with text and ID search | yes | no |
| [SpeedApp](src/commonMain/kotlin/providers/SpeedAppSites.kt) | Torrent | 2 sites with text and IMDb search | yes | no |
| [XBTT TCG](src/commonMain/kotlin/providers/XbttSites.kt) | Torrent | 7 sites, text and categories | yes | no |

The following families add another 103 sites. All are disabled by default.

| Family | Sites | Family | Sites |
|---|---:|---|---:|
| [THX](src/commonMain/kotlin/providers/ThxSites.kt) | 3 | [RarTracker](src/commonMain/kotlin/providers/RarTrackerSites.kt) | 3 |
| [TorrentPier](src/commonMain/kotlin/providers/TorrentPierSites.kt) | 10 | [Tracker forums](src/commonMain/kotlin/providers/ForumSites.kt) | 9 |
| [phpBB](src/commonMain/kotlin/providers/PhpBBSites.kt) | 6 | [TS Special Edition](src/commonMain/kotlin/providers/TsSpecialSites.kt) | 12 |
| [xbtit](src/commonMain/kotlin/providers/XbtitSites.kt) | 15 | [TBDev](src/commonMain/kotlin/providers/TbDevSites.kt) | 10 |
| [U-232](src/commonMain/kotlin/providers/U232Sites.kt) | 5 | [NetVision](src/commonMain/kotlin/providers/NetVisionSites.kt) | 6 |
| [XWT](src/commonMain/kotlin/providers/XwtSites.kt) | 3 | [3xT](src/commonMain/kotlin/providers/ThreeXtSites.kt) | 4 |
| [TorrentTrader](src/commonMain/kotlin/providers/TorrentTraderSites.kt) | 5 | [Gazelle HTML](src/commonMain/kotlin/providers/GazelleHtmlSites.kt) | 10 |
| [UNIT3D HTML](src/commonMain/kotlin/providers/Unit3dHtmlSites.kt) | 2 | | |

Another 74 opt-in providers cover [WordPress and DataLife sites](src/commonMain/kotlin/providers/BlogSites.kt),
[other web listings](src/commonMain/kotlin/providers/WebSites.kt) and [JSON and feed providers](src/commonMain/kotlin/providers/DiscoverySites.kt).
These include 72 torrent sources and two Usenet sources. NZBIndex accepts an optional API key.
Headphones VIP uses a username and password and sends the configured API key when supplied.
Postman needs an HTTP client with I2P access. TorrentsCSV requires at least three characters
and has no latest feed. showRSS searches its own feed locally. Use `showrss` or
`showrss-yml` to select it. The generic `torrent-rss-feed` key no longer selects showRSS.

`TorrentProvider.capabilities` has the details. Sites move, change and block clients at any time, so expect errors.

## Upgrading to 1.0.0-alpha01

Recompile consumers against this release. `TorrentSearch` and `TorrentProvider` implement
`AutoCloseable`. The existing `TorrentSearch.dispose()` delegates to `close()`. A search
owns its built-in providers and its default HTTP client. Supplying a client or custom provider
leaves ownership with the caller.

Use one client for the lifetime of the search. Each provider attaches its own credentials
and keeps an independent cookie jar and login state. Configure a supplied client with
`followRedirects = false`, without `HttpCookies`, global credentials or plugins that
rewrite the destination. All routes reject automatic redirects and shared cookie storage.
The library follows up to three same-origin GET redirects within the request timeout,
pacing each hop and applying current session cookies. A change of scheme, host or port
ends the request. POST requests are never replayed. Redirects to known sign-in pages
return `LoginRefused`.

Custom caches now implement suspending `load` and `save` with complete pages. Update exhaustive
matches on `ResolveResult.Error` to handle `Unavailable` when a saved release has disappeared
or no longer has a unique match.

Custom providers can remove overrides of the deprecated `TorrentProvider.tokenPath`.
The protected `BaseTorrentProvider` helpers `httpGet`, `httpPostForm` and `httpPostJson`
now return a `ProviderPage`. Use `page.bodyOrElse { return it }` to propagate errors from
a search, or inspect `page.body` and `page.error` directly.

## Usage

```kotlin
val torrentSearch = TorrentSearch()

// Supply a title or a media ID supported by the provider
val result = torrentSearch.search {
    content = "big buck bunny"

    category = Category.ALL // Optional: Filter by category
    imdbId = "tt..." // Optional: Find by IMDB id instead of content
    tmdbId = 534 // Optional: Find by TMDB id instead of content
    tvdbId = 874 // Optional: Find by TVDB id instead of content
    doubanId = 123456 // Optional: Douban subject ID on supported NexusPHP routes
    season = 1 // Optional: Find a season of a show
    episode = 2 // Optional: Find a single episode of the season
    airDate = "2026-12-27" // Optional: Find an episode of a daily show
    year = 2008 // Optional: Find a movie of this year
    limit = 20 // Optional: Limit results per provider endpoint
}

println(result.torrents().toList())
// Close torrentSearch when the application stops.
```

Some providers may require additional requests to resolve download information for a `TorrentDescription`.
This can be checked on the individual `TorrentDescription`s or for the whole collection returned by a provider.

```kotlin
val searchResult = torrentSearch.search { /* ... */ }

val unresolved = searchResult.torrents().filter { !it.isResolved }.toList()

val resultSet = torrentSearch.resolve(unresolved)

val torrent = resultSet.resolved.first()

// Now you can access `torrent.magnetUrl` and `torrent.hash`
```

Usenet results have the `protocol` `USENET` and an `nzbUrl`. It may contain your API key, so don't show or log it.
Everything a provider doesn't tell is `null`.

## A single provider

Each provider can be used without `TorrentSearch`. Reuse one provider per account.
Close it when removing the account or replacing its configuration. Let active operations
finish before replacing credentials. Multiple accounts may share the same HTTP client.

```kotlin
val httpClient = HttpClient { followRedirects = false }
val provider = BuiltInProviders.create(
    name = "nyaa",
    httpClient = httpClient,
    config = ProviderConfig(
        baseUrl = "https://...", // Optional: see provider.knownBaseUrls
        apiKey = "...", // Only for providers with an account
    ),
)

provider.search(
    TorrentQuery {
        content = "big buck bunny"
        category = Category.ANIME
    },
)
provider.latest(Category.ANIME, page = 1)
```

With `TorrentSearch`, pass the same settings as `providerConfigs = mapOf("nyaa" to ProviderConfig(...))`.
Use `torrentSearch.provider("nyaa")` to get that shared instance without enabling it for
aggregate searches. Each search instance holds one account per route. Use standalone providers
for multiple accounts on the same route. Calling `providers()` initializes the full catalog.
For a settings screen, read `BuiltInProviders.definitions` instead.

## Saving and downloading releases

Keep the original query, including its page, when saving a search result. For a latest listing
use `item.latestReference(category, page)`. Store the configured account ID alongside the reference.
The reference includes the query and release identity. It omits download links, detail URLs,
cookies and request headers. Treat queries and titles as private data.

```kotlin
val query = TorrentQuery { content = "Sintel" }
val page = provider.search(query) as? ProviderResult.Success ?: return
val item = page.torrents.singleOrNull() ?: return
val saved = Json.encodeToString(item.reference(query))

// Later, with the same route and current account credentials
val reference = Json.decodeFromString<ReleaseReference>(saved)
val result = provider.resolve(reference)
if (result is ResolveResult.Error) return
val file = result.torrents.singleOrNull() ?: return
when (val download = provider.download(file)) {
    is MagnetDownload -> enqueueMagnet(download.url)
    is DownloadRequest -> fetchFile(download.method, download.url, download.headers)
    null -> return
}
```

The example uses kotlinx.serialization JSON and application-supplied download handlers.
`torrentSearch.resolve(reference)` also selects the route for you. NexusPHP JSON can rebuild
the file request from the numeric ID. Other routes repeat the original page request and resolve
the unique match using current credentials. A moved or ambiguous listing returns
`ResolveResult.Error.Unavailable`. Refresh the search and ask for a new selection in that case.

If resolution yields several files, let the user choose. Save `reference.selectVariant(file)`
to pin the selected file ID across refreshes. Use `provider.download(file)` immediately when
the result is already resolved. Refresh from the original reference if the file link expires.
Respect account limits and tracker rules when retrying. Resolution can post thanks on sites
where the caller explicitly enabled that behavior.

## Provider definitions

`BuiltInProviders.definitions` lists the sites without starting sessions. Use `find(name)` for a name,
display name or alias and `findByHost(host)` for an exact current or legacy hostname.
Hosts shared by multiple protocols require `findByHost(host, protocol)`. For example,
`feed.animetosho.net` serves both `animetosho` and `animetosho-usenet`.
Each definition includes a stable lowercase ID, categories, authentication requirements,
supported searches, paging and download methods. An empty language set means unknown.

Persist `ProviderDefinition.id` to reopen the same route. Use `serviceId` and
`BuiltInProviders.routesFor(serviceId)` to group related routes, including the torrent
and Usenet versions of AnimeTosho. A shared hostname alone does not group services.

`findByHost` returns null for ambiguous hosts. For imports, `candidatesByHost` lists
current addresses before legacy names. If the exact hostname has no entry,
the registry tries adding or removing one `www.` prefix. This lookup convenience never
changes which origins can receive credentials. `resolveByHost` prefers current addresses
within the requested protocol. An explicit provider ID or alias must match the host.
Other supplied hints must agree. Ties return null. Pass a hostname without a URL scheme,
port or path.

```kotlin
val routes = BuiltInProviders.candidatesByHost("kinozal.me", Protocol.TORRENT)
val selected = BuiltInProviders.resolveByHost(
    "kinozal.me", protocol = Protocol.TORRENT, download = DownloadType.MAGNET,
)
val forum = BuiltInProviders.resolveByHost("forums.mvgroup.org", searchPath = "/forumtracker.php")
```

Use `authenticationOptions` to present complete sign-in choices. Each option exposes
`credentials` for full use, `searchCredentials` for searches alone, the account's
`access` level and the corresponding `searchPath`. `optionalCredentials` lists
extra fields such as the optional NZBIndex key. `authenticationFor(config)` checks
which fields are present without attempting a login. It prefers an API key, then
session cookies, then a password login. On a shared host, supplying account credentials
to `resolveByHost` prevents an incomplete login from silently selecting a public route.

```kotlin
val site = requireNotNull(BuiltInProviders.find("13city"))
val config = ProviderConfig(apiKey = token)
val query = TorrentQuery { content = "Example" }
val searchable = site.canSearch(query, config)
val readyToDownload = site.authenticationFor(config) != null
```

`canSearch(query)` checks the query separately from the account. Use
`supportedIds(SearchMode.EPISODE)` to discover which IDs work without a title.
The other modes are `MOVIE`, `SHOW` and `DAILY`. Pass a config to `canSearch(query, config)`
to check credential-specific searches too. For example, Das Unerwartete accepts TMDB IDs
through its XML API with an API key.

Use `contentCategories` for display and deciding which sites are relevant. A lone
`ALL` means general or unknown coverage. For example, `gay-torrents` lists `XXX` as
its content but accepts only `ALL` in requests. Keep using `capabilities.categories`
and `canSearch` for the actual query. These hints do not filter individual results.

`categoryFiltering(category, latest)`
distinguishes server filtering, local filtering, an accepted category with no filter,
and an unsupported category. For example, The Pirate Bay filters latest results locally.

Enable additional sites by name. Use a separate API key for each account.

```kotlin
val search = TorrentSearch(enableDefaultProviders = false)
search.enableProvider("aither", apiKey = aitherKey)
search.enableProvider("nzbfinder", apiKey = finderKey)
search.enableProvider("animetosho")
```

Use `ProviderDefinition.requiredCredentials` to determine which settings to request.
NexusPHP JSON uses an API token for search and a separate passkey for download.
For the 32 paired sites, both the original ID and its `-api` alias select JSON.
Select the `-html` route explicitly for cookies or a supported form login. For example,
`13city-html` accepts a session cookie. Use `BuiltInProviders.routesFor("13city")` to list both routes.
A failed API request never switches to HTML. Where `PIN` is optional, supply a current
two-factor code in `ProviderCredentials.pin` if required by the login page.
Resolve selected results with `provider.resolve(selected)` before requesting files.
A single AniDub result can resolve to several files with distinct download IDs.
Check `alternativeCredentials` for other accepted combinations. Form-based trackers can also
use a signed-in session via `ProviderConfig.cookies`. Supply cookies when a site asks for a
CAPTCHA or two-factor code. XBTT TCG requires cookies.
Union Fansub accepts cookies or a forum login on its default tracker address.
Comicat and MioBT accept existing cookies or a caller-supplied `ChallengeSolver` that
opens the visitor check and returns the resulting session cookies.

For AvistaZ, pass the tracker PID as `ProviderCredentials.passkey` alongside the username and password.
For SpeedApp, use the account email as `username`. Both families also accept an existing bearer
token in `ProviderConfig.apiKey`.

For sites requiring a PIN or CSRF token, use `ProviderCredentials.pin` or `csrfToken`.
Use HTTPS for account credentials. The catalog lists only HTTP addresses for 3D Torrents,
DimeADozen, Drugari, Fényárnyék, HDRoute, KinoRun, Korsar and Red Star Torrent.
The library tries HTTPS by default for these sites and never automatically downgrades to HTTP.

When `ProviderDefinition.requiresTrackerThanks` is true, the site records thanks on the
account before it releases a file. Search never sends thanks. Only enable
`ProviderConfig(allowTrackerThanks = true, cookies = accountCookies)` for an account
that has agreed to this action. Pass only the selected releases to `resolve`.
When `requiresThanksComment` is true (Torrent Heaven), resolution also requires
`trackerThanksComment`. The tracker receives the text you supply as an account comment.

The 146 additional sites are disabled by default. See their
[JSON](src/commonMain/kotlin/providers/MemberApiSites.kt),
[browse](src/commonMain/kotlin/providers/MemberBrowseSites.kt),
[web](src/commonMain/kotlin/providers/MemberWebSites.kt),
[custom API](src/commonMain/kotlin/providers/CustomApiSites.kt) and
[custom web](src/commonMain/kotlin/providers/CustomWebSites.kt) profiles for request details.
`postman-api`, `hellashut` and `kinozal-magnet` select alternate routes.
`pwtorrents`, `totheglory`, `fappaizuri` and `trezzor` share their respective
session-based definitions. Use existing account cookies for interactive login flows.

For FileList, supply a username and passkey. For HDBits, supply a username and API key.
PassThePopcorn takes its API user as `username`. GazelleGames requires both an API key
and a passkey. Postman requires a client configured for I2P.

```kotlin
val api = BuiltInProviders.create(
    "13city", httpClient, ProviderConfig(ProviderCredentials(passkey = passkey), apiKey = token),
)
val html = BuiltInProviders.create(
    "thevault", httpClient, ProviderConfig(cookies = accountCookies, userAgent = browserAgent),
)
```

For file downloads, call `provider.downloadRequest(torrent)` on the provider that returned the result.
Use its `method` and send its headers only to the returned URL. HDSky requires POST. Disable automatic redirects for requests with cookies or authorization headers.
Keep resolved files' URLs and request headers out of logs and caches.

Site profiles use the [v11 indexer catalog](https://github.com/Prowlarr/Indexers/tree/84efb4528e4121d43a692200a43c6be836dd8376/definitions/v11)
and [named presets](https://github.com/Prowlarr/Prowlarr/tree/c7e320583bcf035dc2ab5ea4456dd14e7d6deea9/src/NzbDrone.Core/Indexers/Definitions)
as references. Tests use simulated responses. Check the current site rules before relying on
seed time or ratio defaults. No indexer service is required.

For sites with their own API, use `torrentsearch.providers.znab` or `torrentsearch.providers.unit3d`.
These clients query the site directly. Replace the example addresses and category IDs with the site's values.

```kotlin
val feed = znab(
    name = "feed",
    displayName = "Example Torznab",
    addresses = listOf("https://feed.example"),
    protocol = Protocol.TORRENT,
)
val tracker = unit3d(
    name = "tracker",
    displayName = "Example UNIT3D",
    addresses = listOf("https://tracker.example"),
    categories = mapOf(Category.MOVIES to listOf(1), Category.TV to listOf(2, 4)),
)
val search = TorrentSearch(
    httpClient = httpClient,
    enableDefaultProviders = false,
    providers = listOf(
        feed.create(httpClient, ProviderConfig(apiKey = feedKey)),
        tracker.create(httpClient, ProviderConfig(apiKey = trackerKey)),
    ),
)
```

For Newznab use `Protocol.USENET`. UNIT3D uses bearer authentication by default.
Keep download URLs and magnets private as they can contain account credentials.

Only set `access = ProviderAccess.PUBLIC` for a known public source. Custom providers default to
`UNKNOWN`. The protected `buildPublicMagnet(hash, title)` helper returns null for non-public sources
and invalid hashes. The deprecated `formatMagnet` returns an empty string in those cases.
Use a supplied magnet unchanged before considering a generated one. To select a download,
`torrent.preferredDownloadUrl(provider.access)` prefers the original file for private, semi-private
and unknown sources, and for releases marked private on a public site. Public magnets use a small built-in list reviewed against
[trackers_best.txt](https://github.com/ngosang/trackerslist/blob/master/trackers_best.txt) at release time.

## Grouping results

`result.torrents()` streams every entry. `result.mergedTorrents()` waits for the page and groups
matching torrent hashes across all pages loaded so far. Each group keeps the individual sources,
links and seeding rules. Repeated entries from the same provider are skipped when their IDs and
hashes match. Titles alone never identify duplicates. Use `TorrentGroups.add` and `results()`
to build snapshots incrementally from a single collector.

Each `TorrentSearch` instance runs up to eight provider searches at once across queries and pages.

## Errors

A successful page can be empty after local category filtering. Check `hasMoreResults`
before stopping. Sites with a fixed page size can reuse one server page for up to
30 seconds when a smaller `limit` splits it across calls. Set `skipCache` to fetch it again.

Requests that fail return one of these errors.

| `ProviderResult.Error` | Reason |
|---|---|
| `NetworkError` | The site can't be reached or is too slow |
| `Blocked` | The site refuses to answer, `reason` tells if it wants to check the browser |
| `RateLimited` | Too many requests, or the limit of the account is reached |
| `LoginRefused` | Credentials are missing, invalid or expired |
| `UnexpectedPage` | The site has changed, or the address belongs to another one |
| `RequestError` | Any other HTTP status |
| `InvalidQueryError` | Unsupported query, wrong route or incompatible HTTP client configuration |
| `UnknownError` | A provider threw an exception |

`retryAfter` is the time to wait, if the site said so. Between two requests to the same site, wait for at least
`capabilities.minimumDelay`.

To get past pages that check the browser, implement a [`ChallengeSolver`](src/commonMain/kotlin/ChallengeSolver.kt)
and set it in the `ProviderConfig`. The library doesn't have one.

## Caching

An optional [`TorrentProviderCache`](src/commonMain/kotlin/TorrentProviderCache.kt)
stores complete `ProviderResult.Success` pages, including pagination and resolution flags.
Key entries by route, base URL and complete query. Cache failures fall back to normal searches.
Only anonymous public searches are eligible, and pages containing private releases are excluded.
Use `skipCache = true` to bypass caching for a search.

## Offline catalog reconciliation

The [catalog snapshot](src/jvmTest/resources/prowlarr.tsv) records 663 rows from the
[v11 definitions](https://github.com/Prowlarr/Indexers/tree/84efb4528e4121d43a692200a43c6be836dd8376/definitions/v11)
and [native providers and presets](https://github.com/Prowlarr/Prowlarr/tree/c7e320583bcf035dc2ab5ea4456dd14e7d6deea9/src/NzbDrone.Core/Indexers/Definitions).
Run the [catalog tests](src/jvmTest/kotlin/CatalogReconciliationTest.kt) with cached Gradle dependencies.

```sh
./gradlew --offline jvmTest --tests '*CatalogReconciliationTest' --rerun
```

The tests match upstream keys to 638 non-sample routes, verify shared login options
and separate HTML/API routes, and check the protocol for every match. Four generic
connectors and two local services have no built-in route. Mock requests exercise
titles, media IDs, category filters, latest listings and pagination. The checks use
dummy credentials and never contact trackers.

To also compare the snapshot with local source trees, set either or both paths.
Use `--rerun` after changing those trees so Gradle runs the comparison again.

```sh
export PROWLARR_V11=/path/to/Indexers/definitions/v11
export PROWLARR_DEFINITIONS=/path/to/Prowlarr/src/NzbDrone.Core/Indexers/Definitions
./gradlew --offline jvmTest --tests '*CatalogReconciliationTest' --rerun
```

The comparison reads top-level YAML IDs, active C# provider filenames and literal
preset names. It reports added, removed and duplicate keys. Review upstream format
changes and site behavior separately. When updating the baseline, review each changed
row, update the pinned revisions and counts, and add fixtures for changed requests
or responses. Keep the snapshot independent of the registry so a missing route fails
the check.

## Web Demo

The [`web`](web) demo helps with debugging the api and provider implementations, it can be run with
`./gradlew jsBrowserProductionRun` and open [http://localhost:8080](http://localhost:8080) in your browser.

## Download

![Maven Central](https://img.shields.io/maven-central/v/org.drewcarlson/torrentsearch-jvm?label=maven&color=blue)
![Sonatype Nexus (Snapshots)](https://img.shields.io/maven-metadata/v?metadataUrl=https%3A%2F%2Fcentral.sonatype.com%2Frepository%2Fmaven-snapshots%2Forg%2Fdrewcarlson%2Ftorrentsearch-jvm%2Fmaven-metadata.xml&label=nexus)

![](https://img.shields.io/static/v1?label=&message=Platforms&color=grey)
![](https://img.shields.io/static/v1?label=&message=Js&color=blue)
![](https://img.shields.io/static/v1?label=&message=Jvm&color=blue)
![](https://img.shields.io/static/v1?label=&message=Linux&color=blue)
![](https://img.shields.io/static/v1?label=&message=macOS&color=blue)
![](https://img.shields.io/static/v1?label=&message=Windows&color=blue)
![](https://img.shields.io/static/v1?label=&message=iOS&color=blue)

```kotlin
repositories {
    mavenCentral()
    // Or snapshots
    maven(url = "https://central.sonatype.com/repository/maven-snapshots/")
}

val torrentsearch_version = "1.0.0-alpha01"

dependencies {
    implementation("org.drewcarlson:torrentsearch:$torrentsearch_version")

    // For Jvm only:
    implementation("org.drewcarlson:torrentsearch-jvm:$torrentsearch_version")
}
```

Note: it is required to specify a Ktor client engine implementation.
([Documentation](https://ktor.io/clients/http-client/multiplatform.html))

```kotlin
dependencies {
    // Jvm/Android
    implementation("io.ktor:ktor-client-okhttp:$ktor_version")
    implementation("io.ktor:ktor-client-android:$ktor_version")
    // iOS
    implementation("io.ktor:ktor-client-darwin:$ktor_version")
    // macOS/Windows/Linux
    implementation("io.ktor:ktor-client-curl:$ktor_version")
    // Javascript/NodeJS
    implementation("io.ktor:ktor-client-js:$ktor_version")
}
``` 

## License

MIT, see [LICENSE](LICENSE)
