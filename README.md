# Real-Time Stream Compaction for Sparse Machine Learning on FPGAs

Code for ACAT 2025 Paper and Poster

## Requirements

- Chisel 6.7.0
- AMD Vivado 2024.2

## Getting started

To generate a standalone sparsity compressor module call

```sh
sbt run
```

In order to run out-of-context evaluation in AMD Vivado, make that Vivado is available on $PATH.

```sh
source run.sh
```

You may find the output artefacts of this repository under `build`

