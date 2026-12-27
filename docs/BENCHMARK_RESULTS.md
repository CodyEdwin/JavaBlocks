# JavaBlocks benchmark results

Measured by `:benchmarks:run` (21.0.13.1, 4 CPU cores, Linux).

| Area | Benchmark | Ops | Unit | Total ms | ops/sec | ns/op | Verified |
|---|---|---:|---|---:|---:|---:|---|
| Core ECS | ECS 10k entities + movement system | 600000 | entity-updates | 313.29 | 1915157 | 522.2 | yes |
| Core Nodes | Node tree transforms + scene tick | 6003000 | transform-updates | 375.37 | 15992402 | 62.5 | yes |
| Serialization | Scene JSON serialize/deserialize (400 nodes) | 8020 | node-roundtrips | 476.49 | 16831 | 59413.3 | yes |
| AI | A* pathfinding 64x64 grid with wall | 100 | paths | 160.69 | 622 | 1606861.0 | yes |
| Scripting | JB Script fib(14) interpreter | 30 | executions | 107.76 | 278 | 3591906.0 | yes |
| Assets | Procedural texture + PNG encode 256x256 | 20 | textures | 859.32 | 23 | 42965775.8 | yes |
| Networking | Delta replication ticks (100 entities, 2 clients) | 300 | ticks | 122.24 | 2454 | 407461.8 | yes |
| Marketplace | H2 marketplace purchases with 70/30 split | 150 | purchases | 2089.33 | 72 | 13928852.6 | yes |
| Editor | Editor undo/redo command churn | 400 | command-cycles | 29.17 | 13714 | 72916.1 | yes |

Notes: timings are single-run wall-clock measurements in a shared 4-core virtual machine using the pure-Java/H2 path; they are intended for regression tracking rather than absolute hardware comparisons. The desktop PBR demo's FPS under software llvmpipe rendering is recorded separately in docs/VERIFICATION.md.
