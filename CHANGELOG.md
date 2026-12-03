# Changelog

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
