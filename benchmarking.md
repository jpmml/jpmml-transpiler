# Protocol #

The effect of transpilation on memory consumption and execution speed can be estimated using the `org.jpmml.evaluator.example.EvaluationExample` command-line application (download the latest JPMML-Evaluator example executable uber-JAR file from the [JPMML-Evaluator releases](https://github.com/jpmml/jpmml-evaluator/releases) page).

For example, evaluating the `LightGBMAudit.pmml` model with the `Audit.csv` input dataset.

Evaluating the model in interpreted mode:

```
$ java -jar pmml-evaluator-example-executable-1.7.9.jar --model LightGBMAudit.pmml --input Audit.csv --output /dev/null --parallelism 1 --prepare true --optimize --intern --loop 1000

-- Timers ----------------------------------------------------------------------
main
             count = 1000
             (...)
            median = 31.18 milliseconds
             (...)
```

Transpiling the model:

```
$ java -jar pmml-transpiler-example-executable-1.5.4.jar --xml-input LightGBMAudit.pmml --jar-output LightGBMAudit.jar
```

Getting help:

```
$ java -jar pmml-transpiler-example-executable-1.5.4.jar --help
```

Evaluating the model in transpiled mode:

```
$ java -jar pmml-evaluator-example-executable-1.7.9.jar --model LightGBMAudit.jar --input Audit.csv --output /dev/null --parallelism 1 --prepare true --optimize --intern --loop 1000

-- Timers ----------------------------------------------------------------------
main
             count = 1000
             (...)
            median = 5.69 milliseconds
             (...)
```

The `--parallelism 1` option disables the parallel evaluation of data records, so that the measurements reflect single-thread execution speed.

In the current case, the transpilation has reduced the median evaluation time from 31 millis (for a batch of 1899 data records) to 6 millis, which is five and a half times difference.

# Results #

The project includes a [benchmarking script](https://github.com/jpmml/jpmml-transpiler/tree/master/pmml-transpiler/src/test/resources/benchmark.sh), which executes a number of Scikit-Learn, LightGBM, XGBoost and R models first in "interpreted mode" (JPMML-Evaluator alone) and then in "transpiled mode" (JPMML-Transpiler on top of JPMML-Evaluator):

```
$ mvn clean package
$ bash pmml-transpiler/src/test/resources/benchmark.sh
```

The reported metric is the median batch prediction time. Absolute timings are rather meaningless. What matters is the ratio between the timings for interpreted mode and transpiled mode, which is called "speed-up factor" in the tables below.

All the benchmarked model PMML documents are available in the [PMML test resources directory](https://github.com/jpmml/jpmml-transpiler/tree/master/pmml-transpiler/src/test/resources/pmml/).

Measured with pmml-evaluator-example-executable-1.7.9.jar and pmml-transpiler-example-executable-1.5.4.jar on openjdk version "21.0.10" 2026-01-20, Intel(R) Core(TM) Ultra 9 185H, Fedora Linux 43 (Workstation Edition).

## Dense datasets

### Audit dataset

Binary classification using three continuous features and five categorical (string) features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| AdaBoostAudit.pmml | 10.79 | 1.63 | 6.6 |
| DecisionTreeAudit.pmml | 1.03 | 0.81 | 1.3 |
| GradientBoostingAudit.pmml | 17.05 | 0.96 | 17.8 |
| HistGradientBoostingAudit.pmml | 32.82 | 5.63 | 5.8 |
| LightGBMAudit.pmml | 31.18 | 5.69 | 5.5 |
| RandomForestAudit.pmml | 13.55 | 2.78 | 4.9 |
| VotingRandomForestAudit.pmml | 12.89 | 2.61 | 4.9 |
| XGBoostAudit.pmml | 33.11 | 4.91 | 6.7 |

### Iris dataset

Multi-class classification using four continuous features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeIris.pmml | 0.10 | 0.12 | 0.8 |
| GradientBoostingIris.pmml | 0.99 | 0.15 | 6.6 |
| HistGradientBoostingIris.pmml | 1.21 | 0.12 | 10.1 |
| LightGBMIris.pmml | 0.78 | 0.11 | 7.1 |
| RandomForestIris.pmml | 0.42 | 0.11 | 3.8 |
| VotingRandomForestIris.pmml | 0.25 | 0.12 | 2.1 |
| XGBoostIris.pmml | 0.95 | 0.14 | 6.8 |

### Auto dataset

Regression using four continuous features and three categorical (integer) features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| AdaBoostAuto.pmml | 1.67 | 0.66 | 2.5 |
| DecisionTreeAuto.pmml | 0.24 | 0.16 | 1.5 |
| GradientBoostingAuto.pmml | 1.25 | 0.13 | 9.6 |
| HistGradientBoostingAuto.pmml | 1.58 | 0.62 | 2.5 |
| IsolationForestAuto.pmml | 2.47 | 0.72 | 3.4 |
| LightGBMAuto.pmml | 1.61 | 0.72 | 2.2 |
| RandomForestAuto.pmml | 2.08 | 0.37 | 5.6 |
| XGBoostAuto.pmml | 2.08 | 0.29 | 7.2 |

## Sparse datasets

### AuditNA dataset

The Audit dataset, with roughly a quarter of all feature values missing.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeAuditNA.pmml | 1.18 | 0.87 | 1.4 |
| LightGBMAuditNA.pmml | 33.49 | 7.72 | 4.3 |
| RandomForestAuditNA.pmml | 14.84 | 2.97 | 5.0 |
| XGBoostAuditNA.pmml | 33.87 | 6.73 | 5.0 |

### AutoNA dataset

The Auto dataset, with roughly a quarter of all feature values missing.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeAutoNA.pmml | 0.26 | 0.18 | 1.4 |
| LightGBMAutoNA.pmml | 1.83 | 1.00 | 1.8 |
| RandomForestAutoNA.pmml | 2.28 | 0.47 | 4.9 |
| XGBoostAutoNA.pmml | 2.43 | 0.50 | 4.9 |
