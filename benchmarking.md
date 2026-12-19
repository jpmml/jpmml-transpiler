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
            median = 31.38 milliseconds
             (...)
```

Transpiling the model:

```
$ java -jar pmml-transpiler-example-executable-1.5.3.jar --xml-input LightGBMAudit.pmml --jar-output LightGBMAudit.jar
```

Getting help:

```
$ java -jar pmml-transpiler-example-executable-1.5.3.jar --help
```

Evaluating the model in transpiled mode:

```
$ java -jar pmml-evaluator-example-executable-1.7.9.jar --model LightGBMAudit.jar --input Audit.csv --output /dev/null --parallelism 1 --prepare true --optimize --intern --loop 1000

-- Timers ----------------------------------------------------------------------
main
             count = 1000
             (...)
            median = 5.24 milliseconds
             (...)
```

The `--parallelism 1` option disables the parallel evaluation of data records, so that the measurements reflect single-thread execution speed.

In the current case, the transpilation has reduced the median evaluation time from 31 millis (for a batch of 1899 data records) to 5 millis, which is six times difference.

# Results #

The project includes a [benchmarking script](https://github.com/jpmml/jpmml-transpiler/tree/master/pmml-transpiler/src/test/resources/benchmark.sh), which executes a number of Scikit-Learn, LightGBM, XGBoost and R models first in "interpreted mode" (JPMML-Evaluator alone) and then in "transpiled mode" (JPMML-Transpiler on top of JPMML-Evaluator):

```
$ mvn clean package
$ bash pmml-transpiler/src/test/resources/benchmark.sh
```

The reported metric is the median batch prediction time. Absolute timings are rather meaningless. What matters is the ratio between the timings for interpreted mode and transpiled mode, which is called "speed-up factor" in the tables below.

All the benchmarked model PMML documents are available in the [PMML test resources directory](https://github.com/jpmml/jpmml-transpiler/tree/master/pmml-transpiler/src/test/resources/pmml/).

Measured with pmml-evaluator-example-executable-1.7.9.jar and pmml-transpiler-example-executable-1.5.3.jar on openjdk version "21.0.10" 2026-01-20, Intel(R) Core(TM) Ultra 9 185H, Fedora Linux 43 (Workstation Edition).

### Audit dataset

Binary classification using three continuous features and five categorical (string) features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeAudit.pmml | 0.92 | 0.64 | 1.4 |
| GradientBoostingAudit.pmml | 16.85 | 2.42 | 7.0 |
| HistGradientBoostingAudit.pmml | 31.00 | 5.61 | 5.5 |
| LightGBMAudit.pmml | 31.38 | 5.24 | 6.0 |
| RandomForestAudit.pmml | 13.41 | 2.68 | 5.0 |
| VotingRandomForestAudit.pmml | 13.64 | 2.60 | 5.2 |
| XGBoostAudit.pmml | 33.77 | 4.85 | 7.0 |

### Iris dataset

Multi-class classification using four continuous features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeIris.pmml | 0.11 | 0.12 | 0.9 |
| GradientBoostingIris.pmml | 0.81 | 0.17 | 4.8 |
| HistGradientBoostingIris.pmml | 1.11 | 0.15 | 7.4 |
| LightGBMIris.pmml | 0.80 | 0.14 | 5.7 |
| RandomForestIris.pmml | 0.42 | 0.14 | 3.0 |
| VotingRandomForestIris.pmml | 0.24 | 0.15 | 1.6 |
| XGBoostIris.pmml | 0.96 | 0.14 | 6.9 |

### Auto dataset

Regression using four continuous features and three categorical (integer) features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeAuto.pmml | 0.11 | 0.09 | 1.2 |
| GradientBoostingAuto.pmml | 1.23 | 0.17 | 7.2 |
| HistGradientBoostingAuto.pmml | 1.61 | 0.61 | 2.6 |
| LightGBMAuto.pmml | 1.59 | 0.73 | 2.2 |
| RandomForestAuto.pmml | 2.03 | 0.40 | 5.1 |
| XGBoostAuto.pmml | 2.00 | 0.29 | 6.9 |
