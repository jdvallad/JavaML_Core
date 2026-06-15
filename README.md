# JavaML Core

A lightweight, dependency-free neural network and machine learning framework built entirely from scratch in pure Java.

## Overview

`JavaML_Core` is the mathematical and architectural foundation for the JavaML ecosystem. Instead of relying on heavy external libraries like TensorFlow or PyTorch, this engine implements its own tensors, backpropagation algorithms, and gradient descent optimizers from the ground up.

It is designed to be highly modular, allowing you to build, train, and stream data through deep neural networks using only standard Java features.

## Key Features

- **Zero Dependencies:** Built entirely using the standard Java Development Kit (JDK). No Maven, no Gradle, no external jars.
- **Cache-Optimized Matrix Math:** Features a custom `Matrix` class with CPU-cache-friendly matrix multiplication algorithms.
- **Out-of-Core Data Streaming:** Includes a `StreamingIterator` that loads massive CSV datasets in manageable mini-batches, preventing `OutOfMemoryError` exceptions on gigabyte-scale files.
- **Dynamic Architectures:** Easily configure multi-layer perceptrons with dynamic input/output scanning, various activations (`relu`, `leakyRelu`, `sigmoid`, `swish`, `tanh`, `softmax`), and cost functions (`meanSquaredError`, `meanAbsoluteError`, `logLoss`).
- **Smart Data Parsing:** Automatically one-hot encodes categorical variables and normalizes continuous variables using on-the-fly mean/standard deviation calculations.

## How to Use

This repository is the **engine**. It does not contain execution drivers, dataset configurations, or parsing logic for specific problems on its own. 

To use `JavaML_Core`, you should clone it alongside an implementation repository (like `JavaML_Mnist` or `JavaML_Claims`) in the same parent directory:

```text
/your-workspace/
├── JavaML_Core/       <-- This repository
└── JavaML_Mnist/      <-- Implementation repository
```

From the parent directory, you can compile the core alongside your implementation:

```bash
javac JavaML_Core/*.java JavaML_Mnist/*.java
```

By keeping the core engine separate, you can easily plug it into multiple distinct machine learning projects without duplicating the foundational math and streaming architecture!