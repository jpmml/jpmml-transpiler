#!/bin/bash

# Benchmarks the evaluation of PMML models in interpreted mode against transpiled mode.
#
# Usage, from the project root directory:
# $ mvn clean package
# $ bash pmml-transpiler/src/test/resources/benchmark.sh [<loops>]
#
# The number of evaluation loops per model defaults to 1000.
# The evaluation is performed serially, in order to measure per-thread execution speed.
#
# All files, including the downloaded JPMML-Evaluator executable, are written into the 'target/benchmark' directory of the project.

set -euo pipefail

if [ ! -t 0 ]; then
	echo "This script must be run from a terminal" >&2
	exit 1
fi

LOOPS=${1:-1000}

ROOT_DIR=$(cd "$(dirname "$0")/../../../.." && pwd)

RESOURCES_DIR=${ROOT_DIR}/pmml-transpiler/src/test/resources
WORK_DIR=${ROOT_DIR}/target/benchmark

JPMML_EVALUATOR_VERSION=$(sed -n 's:.*<jpmml-evaluator.version>\(.*\)</jpmml-evaluator.version>.*:\1:p' ${ROOT_DIR}/pom.xml)
JPMML_EVALUATOR_JAR=${WORK_DIR}/pmml-evaluator-example-executable-${JPMML_EVALUATOR_VERSION}.jar

JPMML_TRANSPILER_JAR=$(ls ${ROOT_DIR}/pmml-transpiler-example/target/pmml-transpiler-example-executable-*.jar)

JAVA="java -Duser.language=en -Duser.country=US"

EVALUATION_OPTIONS="--parallelism 1 --prepare true --optimize --intern --loop ${LOOPS}"

mkdir -p ${WORK_DIR}

if [ ! -f ${JPMML_EVALUATOR_JAR} ]; then
	curl -fsSL -o ${JPMML_EVALUATOR_JAR} https://github.com/jpmml/jpmml-evaluator/releases/download/${JPMML_EVALUATOR_VERSION}/pmml-evaluator-example-executable-${JPMML_EVALUATOR_VERSION}.jar
fi

function median {
	grep "median =" | awk '{print $3}'
}

echo "Measured with $(basename ${JPMML_EVALUATOR_JAR}) and $(basename ${JPMML_TRANSPILER_JAR}) on $(java -version 2>&1 | grep -v '^Picked up' | head -n 1), $(lscpu | sed -n 's/^Model name: *//p'), $(. /etc/os-release && echo ${PRETTY_NAME})"

function benchmark {
	local dataset=$1

	echo
	echo "### ${dataset} dataset"
	echo
	echo "| Model | Interpreted (ms) | Transpiled (ms) | Speed-up factor |"
	echo "| ----- | ---------------- | --------------- | --------------- |"

	for algorithm in "AdaBoost" "DecisionTree" "GradientBoosting" "HistGradientBoosting" "IsolationForest" "LightGBM" "RandomForest" "VotingRandomForest" "XGBoost"; do
		model=${algorithm}${dataset}

		pmml_file=${RESOURCES_DIR}/pmml/${model}.pmml
		if [ ! -f ${pmml_file} ]; then
			continue
		fi

		csv_file=${RESOURCES_DIR}/csv/${dataset}.csv
		jar_file=${WORK_DIR}/${model}.jar

		interpreted=$(${JAVA} -jar ${JPMML_EVALUATOR_JAR} --model ${pmml_file} --input ${csv_file} --output /dev/null ${EVALUATION_OPTIONS} 2> /dev/null | median)

		${JAVA} -jar ${JPMML_TRANSPILER_JAR} --xml-input ${pmml_file} --jar-output ${jar_file} > /dev/null 2>&1

		transpiled=$(${JAVA} -jar ${JPMML_EVALUATOR_JAR} --model ${jar_file} --input ${csv_file} --output /dev/null ${EVALUATION_OPTIONS} 2> /dev/null | median)

		speedup=$(awk "BEGIN {printf \"%.1f\", ${interpreted} / ${transpiled}}")

		echo "| ${model}.pmml | ${interpreted} | ${transpiled} | ${speedup} |"
	done
}

echo
echo "## Dense datasets"

for dataset in "Audit" "Iris" "Auto"; do
	benchmark ${dataset}
done

echo
echo "## Sparse datasets"

for dataset in "AuditNA" "AutoNA"; do
	benchmark ${dataset}
done
