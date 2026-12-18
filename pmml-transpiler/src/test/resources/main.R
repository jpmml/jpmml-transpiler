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

predict_classes = function(model, df, target, categories){
	classes = predict(model, newdata = df, type = "response")
	probabilities = predict(model, newdata = df, type = "prob")

	result = data.frame(classes)
	colnames(result) = c(target)
	result = cbind(result, as.data.frame(probabilities[, categories]))
	colnames(result) = c(target, paste("probability(", categories, ")", sep = ""))

	return (result)
}

#
# Binary classification
#

audit = load_csv("Audit")
audit$Adjusted = as.factor(audit$Adjusted)

set.seed(13)

audit.rf = randomForest(Adjusted ~ ., data = audit, ntree = 17)
store_pmml(audit.rf, "VotingRandomForestAudit")
store_csv(predict_classes(audit.rf, audit, "Adjusted", levels(audit$Adjusted)), "VotingRandomForestAudit")

#
# Multi-class classification
#

iris = load_csv("Iris")

set.seed(13)

iris.rf = randomForest(Species ~ ., data = iris, ntree = 5)
store_pmml(iris.rf, "VotingRandomForestIris")
store_csv(predict_classes(iris.rf, iris, "Species", levels(iris$Species)), "VotingRandomForestIris")
