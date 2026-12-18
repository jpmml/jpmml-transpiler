library("r2pmml")
library("randomForest")

load_csv = function(name){
	return (read.csv(paste("csv/", name, ".csv", sep = ""), stringsAsFactors = TRUE, na.strings = c("N/A", "NA")))
}

store_csv = function(df, name){
	write.csv(df, paste("csv/", name, ".csv", sep = ""), row.names = FALSE, quote = FALSE, na = "N/A")
}

store_pmml = function(model, name){
	r2pmml(model, paste("pmml/", name, ".pmml", sep = ""))
}

store_weighted_pmml = function(model, weights, name){
	store_pmml(model, name)

	path = paste("pmml/", name, ".pmml", sep = "")

	lines = readLines(path)
	lines = gsub("multipleModelMethod=\"majorityVote\"", "multipleModelMethod=\"weightedMajorityVote\"", lines)
	for(i in seq_along(weights)){
		lines = gsub(paste("<Segment id=\"", i, "\">", sep = ""), paste("<Segment id=\"", i, "\" weight=\"", weights[i], "\">", sep = ""), lines)
	}
	writeLines(lines, path)
}

oob_weights = function(model, df){
	votes = predict(model, newdata = df, predict.all = TRUE)$individual
	oob = (model$inbag == 0)

	return (colSums((votes == as.character(model$y)) & oob) / colSums(oob))
}

predict_lm = function(model, df, target){
	values = predict(model, newdata = df)

	result = data.frame(values)
	colnames(result) = c(target)

	return (result)
}

predict_randomForest = function(model, df, target, categories){
	classes = predict(model, newdata = df, type = "response")
	probabilities = predict(model, newdata = df, type = "prob")

	result = data.frame(classes)
	colnames(result) = c(target)
	result = cbind(result, as.data.frame(probabilities[, categories]))
	colnames(result) = c(target, paste("probability(", categories, ")", sep = ""))

	return (result)
}

predict_weighted_randomForest = function(model, weights, df, target, categories){
	votes = predict(model, newdata = df, predict.all = TRUE)$individual

	probabilities = sapply(categories, function(category){ (votes == category) %*% weights }) / sum(weights)
	classes = categories[apply(probabilities, 1, which.max)]

	result = data.frame(classes)
	colnames(result) = c(target)
	result = cbind(result, as.data.frame(probabilities))
	colnames(result) = c(target, paste("probability(", categories, ")", sep = ""))

	return (result)
}

#
# Binary classification
#

audit = load_csv("Audit")
audit$Adjusted = as.factor(audit$Adjusted)

set.seed(13)

audit.rf = randomForest(Adjusted ~ ., data = audit, ntree = 17, keep.inbag = TRUE)
store_pmml(audit.rf, "VotingRandomForestAudit")
store_csv(predict_randomForest(audit.rf, audit, "Adjusted", levels(audit$Adjusted)), "VotingRandomForestAudit")

audit.weights = oob_weights(audit.rf, audit)
store_weighted_pmml(audit.rf, audit.weights, "WeightedVotingRandomForestAudit")
store_csv(predict_weighted_randomForest(audit.rf, audit.weights, audit, "Adjusted", levels(audit$Adjusted)), "WeightedVotingRandomForestAudit")

#
# Multi-class classification
#

iris = load_csv("Iris")

set.seed(13)

iris.rf = randomForest(Species ~ ., data = iris, ntree = 5, keep.inbag = TRUE)
store_pmml(iris.rf, "VotingRandomForestIris")
store_csv(predict_randomForest(iris.rf, iris, "Species", levels(iris$Species)), "VotingRandomForestIris")

iris.weights = oob_weights(iris.rf, iris)
store_weighted_pmml(iris.rf, iris.weights, "WeightedVotingRandomForestIris")
store_csv(predict_weighted_randomForest(iris.rf, iris.weights, iris, "Species", levels(iris$Species)), "WeightedVotingRandomForestIris")

#
# Regression
#

auto = load_csv("Auto")
auto_na = load_csv("AutoNA")

auto.lm = lm(mpg ~ ., data = auto)
store_pmml(auto.lm, "LinearRegressionAutoNA")
store_csv(predict_lm(auto.lm, auto_na, "mpg"), "LinearRegressionAutoNA")
