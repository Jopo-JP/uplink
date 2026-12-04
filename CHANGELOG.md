# Changelog

## [0.5.0](https://github.com/Jopo-JP/uplink/compare/v0.4.0...v0.5.0) (2026-12-04)


### Features

* **api:** apply the Flux network visibility to history series ([f2371eb](https://github.com/Jopo-JP/uplink/commit/f2371eb833519da6249dd8620b9239cf3e141896))
* **api:** serve integrations and the visible Flux networks ([8e94f3e](https://github.com/Jopo-JP/uplink/commit/8e94f3ee62ddead1966dda2e3ae84efd4aa1c762))
* **common:** detect and isolate integrations ([ee1df54](https://github.com/Jopo-JP/uplink/commit/ee1df5471adfdbb47ea6b8166ae895b62f97f3d9))
* **common:** model Flux networks without Flux classes ([5b220d6](https://github.com/Jopo-JP/uplink/commit/5b220d66213c9f12ebabf5d382bb5d412a7c89fc))
* **common:** record integration gauges in the history ([1087714](https://github.com/Jopo-JP/uplink/commit/1087714ce425dd3bcfcdcf10814470dc012ac7ae))
* **integration-flux-networks:** decide which networks a player may see ([9dd47de](https://github.com/Jopo-JP/uplink/commit/9dd47de16f237fed193663035aa1822ef906ae8c))
* **integration-flux-networks:** define the Flux history series ([ee76c20](https://github.com/Jopo-JP/uplink/commit/ee76c20843b3a441136f68340635d0a0b9456540))
* **integration-flux-networks:** read Flux Networks 7.2.1.15 networks ([bfc8870](https://github.com/Jopo-JP/uplink/commit/bfc8870ad3862c29f0694d521df0f56529845e50))
* **mod:** start integrations and sample Flux networks ([e9bf708](https://github.com/Jopo-JP/uplink/commit/e9bf708fddbaa7c72d9e059d04d1b4d56dafd656))
* **web:** add a runtime-axis chart built on uPlot ([0b1731e](https://github.com/Jopo-JP/uplink/commit/0b1731e1f4d12bbb906412e3d4b2f3340e440614))
* **web:** add the Flux page with network history ([0fd7993](https://github.com/Jopo-JP/uplink/commit/0fd799368fa91348b3138e65de7b62a2d093a1a8))
* **web:** format energy with SI prefixes ([f92f81d](https://github.com/Jopo-JP/uplink/commit/f92f81dce76e271fcde9f25f2ba3ee6bea9387dc))

## [0.4.0](https://github.com/Jopo-JP/uplink/compare/v0.3.0...v0.4.0) (2026-12-04)


### Features

* **api:** serve the history on the runtime axis ([21ee700](https://github.com/Jopo-JP/uplink/commit/21ee700548d6e0f758eaced1d876c485557138f4))
* **common:** add the history database with a writer thread ([216d5f0](https://github.com/Jopo-JP/uplink/commit/216d5f0f67509b88b33d30e87c3707f664b9885c))
* **common:** add the history storage budget setting ([977e1dd](https://github.com/Jopo-JP/uplink/commit/977e1dd09335ee6aba7defb7d812648f0595705f))
* **common:** add the history.enabled setting ([317be05](https://github.com/Jopo-JP/uplink/commit/317be0509a49d88f1c95edd1e8f795a07f9fc64c))
* **common:** add the metric model with mergeable aggregates ([f56d14d](https://github.com/Jopo-JP/uplink/commit/f56d14ddf5b8f1b2f9dda914b40f77292be0309c))
* **common:** back up the history with SQLite's online backup ([97d2e6e](https://github.com/Jopo-JP/uplink/commit/97d2e6e2c2ece47895934932aa287039edb60944))
* **common:** decode query parameters of requests ([da50e90](https://github.com/Jopo-JP/uplink/commit/da50e90faacaca073501b52972a7ff0819de21a2))
* **common:** query the history by series, range and resolution ([4057f93](https://github.com/Jopo-JP/uplink/commit/4057f93cea6d8f5efc1af230830178db546c4ffc))
* **common:** read the tick durations since the last sample ([a518627](https://github.com/Jopo-JP/uplink/commit/a51862767c0e2b64cd69d63874dbf29d9a0965c1))
* **common:** record metrics in tiers on the runtime axis ([7be85e4](https://github.com/Jopo-JP/uplink/commit/7be85e4607f1f5b5c8bea7b99aa2b299771f9bb9))
* **common:** sample the live measurements once per active second ([111631e](https://github.com/Jopo-JP/uplink/commit/111631eabe9a86e6313b9adc0d55261175b71436))
* keep the history within its storage budget ([6facb82](https://github.com/Jopo-JP/uplink/commit/6facb82a647b6bf09097ed1ee53d0bd0869dc922))
* **mod:** add /uplink history backup ([eb7cdd7](https://github.com/Jopo-JP/uplink/commit/eb7cdd79b1b6c6a42c78e034d4239618d7ffcc4f))
* **mod:** open the history database with the server ([4c887df](https://github.com/Jopo-JP/uplink/commit/4c887dfa8e7dc4093d749a5f023f42b42d5f15ef))
* **mod:** record the history while the server runs ([0d01c56](https://github.com/Jopo-JP/uplink/commit/0d01c56e5ef8ee8a3a4926bf5cb3ddfcc5f3461d))


### Bug Fixes

* **common:** fall back to coarser tiers where fine buckets are gone ([2b8f4fb](https://github.com/Jopo-JP/uplink/commit/2b8f4fb4c217573871953197d56389be8927a060))


### Documentation

* describe history backups and close M4 ([e52ea56](https://github.com/Jopo-JP/uplink/commit/e52ea56b5d3c9d0833cbbe9ee723c62b7d45ccc8))

## [0.3.0](https://github.com/Jopo-JP/uplink/compare/v0.2.0...v0.3.0) (2026-12-04)


### Features

* accept api tokens with scopes ([e5d7905](https://github.com/Jopo-JP/uplink/commit/e5d79056381cf5ad26983f497b4c17ede5a7ee78))
* add jvm endpoint and event ([544eb43](https://github.com/Jopo-JP/uplink/commit/544eb43b7dd05d2ba95c18dd11fe034fc14590ec))
* add players and dimensions endpoints and events ([3fa5385](https://github.com/Jopo-JP/uplink/commit/3fa5385b726be1a05e6a0f15c0b6a5574cc9b322))
* add server overview and admin-only mod list ([440bd79](https://github.com/Jopo-JP/uplink/commit/440bd794729d61616e2097a072a62b1e51f3098c))
* **common:** describe the running server and its mods ([6bcae53](https://github.com/Jopo-JP/uplink/commit/6bcae53e90afc997b0b5590f859830f6919d89f6))
* **common:** match path parameters in routes ([e06172b](https://github.com/Jopo-JP/uplink/commit/e06172bf4a3851f3ea8c5f148c793ae76665f438))
* **common:** model players and dimensions with per-dimension tick time ([42d7fbf](https://github.com/Jopo-JP/uplink/commit/42d7fbf28c31405b1dfaf5c22e1b979967b60b95))
* **common:** read jvm memory and cpu load ([569f29a](https://github.com/Jopo-JP/uplink/commit/569f29a26ca7497f1d0c70772d0e718a20817daa))
* **common:** store personal settings per player ([19b0ed2](https://github.com/Jopo-JP/uplink/commit/19b0ed2fdd392082298268162854f8fbbe479de5))
* manage api tokens through the api ([0f1bc3b](https://github.com/Jopo-JP/uplink/commit/0f1bc3b43269a82915318c281b015d5c2f745206))
* **mod:** add /uplink token create, list and revoke ([525b75f](https://github.com/Jopo-JP/uplink/commit/525b75f2f35c8c51a5299508e0714d09329c0bea))
* **mod:** show jvm memory and cpu in /uplink status ([4cbf64e](https://github.com/Jopo-JP/uplink/commit/4cbf64e065f80fe92d84d5b1f27e50ece29c29f1))
* **mod:** show players and dimensions in /uplink status ([bfd2956](https://github.com/Jopo-JP/uplink/commit/bfd2956d8eb85df325ba0cc1fe6d2bcb53547cb3))
* read and change personal settings through the api ([0277ef2](https://github.com/Jopo-JP/uplink/commit/0277ef231b29a7656c5a06f1a81690714ebf22ec))
* report whether the server is paused ([02bb092](https://github.com/Jopo-JP/uplink/commit/02bb09296ce029019254c85646e453a1cb135a54))
* **web:** add a settings page for theme and start page ([7a072b6](https://github.com/Jopo-JP/uplink/commit/7a072b6c1383e9a5b5334b59f5e7ce3d6efb4876))
* **web:** add app shell and the four dashboard pages ([d0943eb](https://github.com/Jopo-JP/uplink/commit/d0943ebd0e46d2a4010d5f0f7322e125a8c32dcc))
* **web:** add health state colours to the theme ([5b75d61](https://github.com/Jopo-JP/uplink/commit/5b75d61dcc8bf370f70d3dbf9bff7df5c0488953))
* **web:** assess server health per area ([6eef434](https://github.com/Jopo-JP/uplink/commit/6eef4347abca5ae74f9478a947f9291e6242adf6))
* **web:** manage api tokens on the server page ([0f78569](https://github.com/Jopo-JP/uplink/commit/0f785690e08f917629775f5ec021e8595181eb7d))
* **web:** share one live event stream and query server info ([d1fe9b6](https://github.com/Jopo-JP/uplink/commit/d1fe9b6bc685316b69e71211fe782a10ee899da8))


### Bug Fixes

* **common:** exclude paused time from tps ([4c0af7b](https://github.com/Jopo-JP/uplink/commit/4c0af7b2d6c0802d680cf504ed29715d522d0b79))
* **web:** start only one login challenge per page ([0c8cfd0](https://github.com/Jopo-JP/uplink/commit/0c8cfd045aad2de9850538588c1a601b466557cd))


### Documentation

* mark m3 as complete ([a8b43be](https://github.com/Jopo-JP/uplink/commit/a8b43be9ab4577dbbb06a063c8bd8fb1b6fcdd2e))

## [0.2.0](https://github.com/Jopo-JP/uplink/compare/v0.1.0...v0.2.0) (2026-12-03)


### Features

* authenticate requests by session cookie ([85e90a7](https://github.com/Jopo-JP/uplink/commit/85e90a7eb6946f31b5a6001ee5c2ca031770bedf))
* **common:** authorize routes by role with op level and grant ([266c8b1](https://github.com/Jopo-JP/uplink/commit/266c8b1605c45fcfdab11a9627867ac4323311ce))
* **common:** derive purpose keys from an instance key ([a0a987f](https://github.com/Jopo-JP/uplink/commit/a0a987faaaf01c441515d4b1b588997c268384d7))
* **common:** guard requests against dns rebinding and csrf ([a878407](https://github.com/Jopo-JP/uplink/commit/a878407a08c539f7fda1f8981f408c45b2377f20))
* **common:** hash secrets with hmac and detect a changed key ([7c7bfa7](https://github.com/Jopo-JP/uplink/commit/7c7bfa7f42a903b128671132c7f2d74dfc49333b))
* **common:** issue login codes with lockouts and rate limits ([8f94a73](https://github.com/Jopo-JP/uplink/commit/8f94a7330ad2bead082ff501979b85feff801842))
* **common:** list registered routes with their access ([f3ec41f](https://github.com/Jopo-JP/uplink/commit/f3ec41f1add4fade27a614da9ba4a27c99cf4063))
* **common:** load settings from uplink.json with schema migrations ([9dc35ad](https://github.com/Jopo-JP/uplink/commit/9dc35add74d674f4f513f5accf0d5614401eff78))
* **common:** match trusted proxies by address and cidr range ([aa5e1f8](https://github.com/Jopo-JP/uplink/commit/aa5e1f893ecbc92cf96076b1971da98398e77587))
* **common:** measure tps and mspt from tick hooks ([e23646f](https://github.com/Jopo-JP/uplink/commit/e23646fb8f77cc473bc4afcf9da5c2e1c5625c81))
* **common:** re-check access without session side effects ([648cd2b](https://github.com/Jopo-JP/uplink/commit/648cd2bbdb821672a2e60142637cc128fe005daf))
* **common:** send cookies and empty responses ([2915da6](https://github.com/Jopo-JP/uplink/commit/2915da6e68e2da5257273b93c0168799c495e719))
* **common:** serve the bundled web ui with caching and csp ([5f85e78](https://github.com/Jopo-JP/uplink/commit/5f85e7826d1476027c46fd05e3d0deab8d96df5c))
* **common:** store admin grants per world ([3a8f92a](https://github.com/Jopo-JP/uplink/commit/3a8f92ac2258ca16f9e77fe540b7abf773c408a5))
* **common:** store sessions as hmac hashes with expiry and rotation ([09000ab](https://github.com/Jopo-JP/uplink/commit/09000ab4b1312d0185932dc731626bc12b1e3257))
* **common:** stream server-sent events with one writer per connection ([51763cc](https://github.com/Jopo-JP/uplink/commit/51763cc49b6e18684c2265c979e527eff581c3b6))
* configure public url and trusted proxies ([cf4dbbd](https://github.com/Jopo-JP/uplink/commit/cf4dbbd51c2f43e39e36dfd4046de52d2aa8d0c2))
* log browsers in with a code ([7a6fd73](https://github.com/Jopo-JP/uplink/commit/7a6fd73e2f984f9ad6e569282fba2d2f3ed435fd))
* **mod:** add /uplink admin grant, revoke and list ([62e8c87](https://github.com/Jopo-JP/uplink/commit/62e8c875505912d1cd98b0e0f4c432537b75ec06))
* **mod:** add /uplink link ([c4c8e28](https://github.com/Jopo-JP/uplink/commit/c4c8e281e04dd8feee508e60c40f4b7bb57d2892))
* **mod:** add /uplink sessions to list and log out browsers ([f27edf0](https://github.com/Jopo-JP/uplink/commit/f27edf0df9a8e29ffd1cc4ef5f031b643c9cce3e))
* **mod:** authorize api requests with roles ([fa2636f](https://github.com/Jopo-JP/uplink/commit/fa2636f5241171fd803a60c78d0ca1cb0f4e7eac))
* **mod:** load the instance key on server start ([b118b1a](https://github.com/Jopo-JP/uplink/commit/b118b1aa91fd27bcd256b796392371951b4e962f))
* **mod:** read web server settings from config/uplink.json ([4f8a69f](https://github.com/Jopo-JP/uplink/commit/4f8a69fda68d44d0071f4ab322b6aeb9d0f898ee))
* **mod:** serve the web ui next to the api ([d92d80d](https://github.com/Jopo-JP/uplink/commit/d92d80d10ca91bff498ff2c44080102138628407))
* **mod:** show tps and mspt in /uplink status ([deea5c3](https://github.com/Jopo-JP/uplink/commit/deea5c345a1cef657ddf83e7b5c6aeb794becb22))
* send live tick events at /api/v1/events ([956401e](https://github.com/Jopo-JP/uplink/commit/956401e0588c5f40915e831ba97b955165087737))
* serve tick statistics measured on every loader ([b76c0c2](https://github.com/Jopo-JP/uplink/commit/b76c0c25029ed3907c951c83426a997b8a2ff2ca))
* **web:** add i18next with english source strings ([7b8160f](https://github.com/Jopo-JP/uplink/commit/7b8160fbb7532fa3a02b144d48ef77515afcc59f))
* **web:** generate the api client from the openapi spec ([d4ae6da](https://github.com/Jopo-JP/uplink/commit/d4ae6da8f5116bad5bc219be5f9e3d30587b867c))
* **web:** log in with a code and show live tps ([6c5151b](https://github.com/Jopo-JP/uplink/commit/6c5151bb8be028a3de4a405bf41fc9eea8df2267))


### Bug Fixes

* **mod:** read the mod version from a build resource ([19fca91](https://github.com/Jopo-JP/uplink/commit/19fca91e8e81c3b4d63bd6f1f97482ad91af221e))


### Documentation

* mark m2 as complete ([45b17a8](https://github.com/Jopo-JP/uplink/commit/45b17a8d194a33f891a2b7ad7000ada3494ee6b9))

## 0.1.0 (2026-12-03)


### Features

* **common:** add mod info constants ([7d23e96](https://github.com/Jopo-JP/uplink/commit/7d23e96fdf571f4c316532ab7d0a6108c7e3e760))
* **common:** add uplink's own command permission check ([b17008d](https://github.com/Jopo-JP/uplink/commit/b17008d0125808ffb9a551c77331792489ac59f3))
* **common:** route http requests with default-deny access ([0aec3a8](https://github.com/Jopo-JP/uplink/commit/0aec3a8a5255c5e8403917bcd430aa91b08acf67))
* **common:** serve http with the jdk http server ([e8ebb89](https://github.com/Jopo-JP/uplink/commit/e8ebb8906fc39e3c227e42c33b36f17b0416959e))
* **common:** track uplink lifecycle per logical server ([918ac6d](https://github.com/Jopo-JP/uplink/commit/918ac6df96542b93ca1ae4343d235c72c83d1708))
* **mod:** add /uplink command with an admin status subcommand ([6dc7ec6](https://github.com/Jopo-JP/uplink/commit/6dc7ec660eb2e7460c0efcc3d5d7ffad3272978b))
* **mod:** add loader entrypoints and mod metadata ([0e5a18f](https://github.com/Jopo-JP/uplink/commit/0e5a18f3007248faf3901fdc42b6dede3c7e09ac))
* **mod:** mark uplink as not required on clients ([e8f07c0](https://github.com/Jopo-JP/uplink/commit/e8f07c0d7800e8895b7922b503e0733333531ced))
* **mod:** start and stop uplink with the logical server ([e324e0d](https://github.com/Jopo-JP/uplink/commit/e324e0d5525facc9931fc6e2155d5e989ebd84fe))
* **mod:** start the web server with the logical server ([8e19f9f](https://github.com/Jopo-JP/uplink/commit/8e19f9f447178e441eb4230d7bfb566073a7508a))


### Bug Fixes

* **forge:** add pack metadata for the mod resource pack ([eabc50a](https://github.com/Jopo-JP/uplink/commit/eabc50a61796fb4c2da1f8d22b34956998cb1b0f))
