# Protocol #

The effect of transpilation on memory consumption and execution speed can be estimated using the `org.jpmml.evaluator.example.EvaluationExample` command-line application (download the latest JPMML-Evaluator example executable uber-JAR file from the [JPMML-Evaluator releases](https://github.com/jpmml/jpmml-evaluator/releases) page).

For example, evaluating the `LightGBMAudit.pmml` model with the `Audit.csv` input dataset.

Evaluating the model in interpreted mode:

```
$ java -jar pmml-evaluator-example-executable-1.7.9.jar --model LightGBMAudit.pmml --input Audit.csv --output /dev/null --parallelism 1 --optimize --intern --loop 1000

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
$ java -jar pmml-evaluator-example-executable-1.7.9.jar --model LightGBMAudit.jar --input Audit.csv --output /dev/null --parallelism 1 --loop 1000

-- Timers ----------------------------------------------------------------------
main
             count = 1000
             (...)
            median = 6.05 milliseconds
             (...)
```

The `--parallelism 1` option disables the parallel evaluation of data records, so that the measurements reflect single-thread execution speed.

In the current case, the transpilation has reduced the median evaluation time from 31 millis (for a batch of 1899 data records) to 6 millis, which is more than five times difference.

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
| DecisionTreeAudit.pmml | 1.38 | 1.02 | 1.4 |
| GradientBoostingAudit.pmml | 17.81 | 3.36 | 5.3 |
| HistGradientBoostingAudit.pmml | 33.99 | 6.31 | 5.4 |
| LightGBMAudit.pmml | 31.38 | 6.05 | 5.2 |
| RandomForestAudit.pmml | 14.10 | 3.50 | 4.0 |
| VotingRandomForestAudit.pmml | 13.55 | 3.15 | 4.3 |
| XGBoostAudit.pmml | 33.40 | 5.63 | 5.9 |

### Iris dataset

Multi-class classification using four continuous features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeIris.pmml | 0.14 | 0.12 | 1.2 |
| GradientBoostingIris.pmml | 0.71 | 0.15 | 4.7 |
| HistGradientBoostingIris.pmml | 0.97 | 0.14 | 6.9 |
| LightGBMIris.pmml | 0.75 | 0.15 | 5.0 |
| RandomForestIris.pmml | 0.47 | 0.19 | 2.5 |
| VotingRandomForestIris.pmml | 0.29 | 0.15 | 1.9 |
| XGBoostIris.pmml | 0.71 | 0.15 | 4.7 |

### Auto dataset

Regression using four continuous features and three categorical (integer) features.

| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |
| ----- | ---------------- | --------------- | --------------- |
| DecisionTreeAuto.pmml | 0.30 | 0.24 | 1.2 |
| GradientBoostingAuto.pmml | 1.32 | 0.37 | 3.6 |
| HistGradientBoostingAuto.pmml | 1.73 | 0.83 | 2.1 |
| LightGBMAuto.pmml | 1.79 | 0.99 | 1.8 |
| RandomForestAuto.pmml | 2.21 | 0.64 | 3.5 |
| XGBoostAuto.pmml | 2.18 | 0.56 | 3.9 |
