# Color getter through JNI and FFM (2026-11-25)

`FfmUpcallSuite` reads the real game's `zombie.core.Color.getR()` from C# through five paths. Within each benchmark's setup, all paths share one Color. Java binds a method handle to that object and exposes it through `Linker.upcallStub`; C# caches its address as `delegate* unmanaged<float>`. JNI caches the method id and, for the raw variant, the function pointer. Both use normal .NET unmanaged calls, without suppressing GC transitions.

The bound FFM callback measured 22.76 ns per call, about 2.7 times faster than raw JNI (61.66 ns). This measures repeated invocation of a callback bound to one receiver. Callback construction, arena disposal, JNI setup, receiver lookup and general exception transport are outside the measurement. A general game-object bridge would need to account for those costs separately. The direct Wrench and Kahlua cases include a local frame and Lua scope amortized across 1000 calls.

Before timing, setup changes the same Color's red field to 0.75 and then back to 0.5, checking that all five paths return the expected sum at both values. Every measured loop returns its sum. The callback lives in a shared arena, retained through a JNI global reference and closed during cleanup. This getter simply reads a field and cannot throw for the bound non-null receiver; broader FFM wrappers need to catch Java exceptions before they leave the upcall.

Run from the Wrench repository, with JDK 22 or later and the game installed (`PZ_DIR` can override the default location):

```sh
dotnet build Wrench.Benchmarks/Wrench.Benchmarks.csproj -c Release --disable-build-servers -m:1 -p:UseSharedCompilation=false
dotnet Wrench.Benchmarks/bin/Release/net11.0/Wrench.Benchmarks.dll --filter '*FfmUpcallSuite*' --warmupCount 5 --iterationCount 12 --iterationTime 500
```

The benchmark JVM enables native access for the unnamed module. This run used OpenJDK 25.0.4.1+1 (Red Hat), with fixtures compiled for Java 22. BenchmarkDotNet ran at normal priority because raising process priority was unavailable. The FFM result had a wider confidence interval (19.82–25.71 ns); treat the speedup as approximate. Allocation figures below cover .NET managed allocations, not the Java heap.

```text
BenchmarkDotNet v0.15.8, Linux Fedora Linux 44 (Forty Four)
AMD Ryzen 9 7950X3D 2.99GHz, 1 CPU, 32 logical and 16 physical cores
.NET SDK 11.0.100-rc.3.26522.148
  [Host] : .NET 11.0.0 (11.0.0-rc.3.26522.148, 11.0.26.52348), X64 RyuJIT x86-64-v4

Toolchain=InProcessEmitToolchain  IterationCount=12  IterationTime=500ms
WarmupCount=5
```

| Method | Mean | Error | StdDev | Ratio | RatioSD | Gen0 | Allocated |
|---|---:|---:|---:|---:|---:|---:|---:|
| color.GetR() raw JNI | 61.66 ns | 1.071 ns | 0.836 ns | 1.00 | 0.02 | - | - |
| color.GetR() JNI with exception check | 64.61 ns | 0.678 ns | 0.449 ns | 1.05 | 0.02 | - | - |
| color.GetR() bound FFM upcall | 22.76 ns | 2.943 ns | 2.297 ns | 0.37 | 0.04 | - | - |
| color.GetR() direct Wrench wrapper | 128.15 ns | 5.884 ns | 4.594 ns | 2.08 | 0.08 | - | - |
| color.GetR() through Kahlua | 194.40 ns | 4.583 ns | 3.578 ns | 3.15 | 0.07 | 0.0011 | 56 B |

Error is half of the 99.9% confidence interval. BenchmarkDotNet removed two upper outliers from the checked-JNI case; the other cases retain all 12 measurements. Raw reports are generated under `BenchmarkDotNet.Artifacts/results/Wrench.Benchmarks.Suites.FfmUpcallSuite-report.*`.
