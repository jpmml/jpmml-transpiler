/*
 * Copyright (c) 2019 Villu Ruusmann
 *
 * This file is part of JPMML-Transpiler
 *
 * JPMML-Transpiler is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * JPMML-Transpiler is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with JPMML-Transpiler.  If not, see <http://www.gnu.org/licenses/>.
 */
package org.jpmml.translator;

import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Iterables;
import com.sun.codemodel.JBlock;
import com.sun.codemodel.JClass;
import com.sun.codemodel.JClassAlreadyExistsException;
import com.sun.codemodel.JCodeModel;
import com.sun.codemodel.JConditional;
import com.sun.codemodel.JDefinedClass;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JFieldVar;
import com.sun.codemodel.JForLoop;
import com.sun.codemodel.JInvocation;
import com.sun.codemodel.JMethod;
import com.sun.codemodel.JTypeVar;
import com.sun.codemodel.JVar;
import org.dmg.pmml.DataDictionary;
import org.dmg.pmml.DataField;
import org.dmg.pmml.DataType;
import org.dmg.pmml.DefineFunction;
import org.dmg.pmml.DerivedField;
import org.dmg.pmml.Expression;
import org.dmg.pmml.Field;
import org.dmg.pmml.MathContext;
import org.dmg.pmml.MiningField;
import org.dmg.pmml.MiningFunction;
import org.dmg.pmml.MiningSchema;
import org.dmg.pmml.Model;
import org.dmg.pmml.OpType;
import org.dmg.pmml.PMML;
import org.dmg.pmml.PMMLObject;
import org.dmg.pmml.Target;
import org.dmg.pmml.TargetValue;
import org.dmg.pmml.Visitor;
import org.dmg.pmml.VisitorAction;
import org.jpmml.codemodel.JCodeModelUtil;
import org.jpmml.codemodel.JWrappedExpression;
import org.jpmml.evaluator.Classification;
import org.jpmml.evaluator.EvaluationContext;
import org.jpmml.evaluator.InputField;
import org.jpmml.evaluator.ModelManager;
import org.jpmml.evaluator.PMMLManager;
import org.jpmml.evaluator.ProbabilityDistribution;
import org.jpmml.evaluator.Regression;
import org.jpmml.evaluator.SimpleTypeInfo;
import org.jpmml.evaluator.TargetField;
import org.jpmml.evaluator.TargetUtil;
import org.jpmml.evaluator.TypeInfo;
import org.jpmml.evaluator.TypeUtil;
import org.jpmml.evaluator.Value;
import org.jpmml.evaluator.ValueFactory;
import org.jpmml.evaluator.ValueFactoryFactory;
import org.jpmml.evaluator.ValueMap;
import org.jpmml.evaluator.Vote;
import org.jpmml.evaluator.java.JavaModel;
import org.jpmml.model.IndexableUtil;
import org.jpmml.model.PMMLException;
import org.jpmml.model.UnsupportedAttributeException;
import org.jpmml.model.UnsupportedElementListException;
import org.jpmml.model.visitors.ActiveFieldFinder;
import org.jpmml.model.visitors.FieldResolver;
import org.jpmml.translator.tree.DiscreteValueFinder;

abstract
public class ModelTranslator<M extends Model> extends ModelManager<M> {

	public ModelTranslator(PMML pmml, M model){
		super(pmml, model);

		MathContext mathContext = model.getMathContext();
		switch(mathContext){
			case FLOAT:
			case DOUBLE:
				break;
			default:
				throw new UnsupportedAttributeException(model, mathContext);
		}
	}

	public JExpression translate(TranslationContext context){
		M model = getModel();

		inferDefaultTargetType();

		JDefinedClass javaModelClazz = PMMLObjectUtil.createMemberClass(Modifiers.PUBLIC_STATIC_FINAL, IdentifierUtil.create(JavaModel.class.getSimpleName(), model), context);

		javaModelClazz._extends(JavaModel.class);

		DiscreteValueFinder discreteValueFinder = new DiscreteValueFinder();
		discreteValueFinder.applyTo(model);

		context.putDiscreteFieldValues(javaModelClazz, discreteValueFinder.getFieldValues());

		Set<String> activeFieldNames = context.getActiveFieldNames();
		activeFieldNames.clear();

		try {
			context.pushOwner(javaModelClazz);

			createEvaluateMethod(context);
		} catch(PMMLException pe){
			throw pe.ensureContext(model);
		} finally {
			context.popOwner();
		}

		JWrappedExpression expression = new JWrappedExpression(context._new(javaModelClazz));

		TranslatedModel translatedModel = new TranslatedModel(model)
			.setExpression(expression)
			.setActiveFields(new LinkedHashSet<>(activeFieldNames));

		context.addTranslation(model, translatedModel);

		return expression;
	}

	public void createEvaluateMethod(TranslationContext context){
		M model = getModel();

		MiningFunction miningFunction = model.requireMiningFunction();
		switch(miningFunction){
			case REGRESSION:
				{
					JMethod regressorMethod = (JMethod)translateRegressor(context);

					createEvaluateRegressionMethod(regressorMethod, context);
				}
				break;
			case CLASSIFICATION:
				{
					JMethod classifierMethod = (JMethod)translateClassifier(context);

					createEvaluateClassificationMethod(classifierMethod, context);
				}
				break;
			default:
				throw new UnsupportedAttributeException(model, miningFunction);
		}
	}

	public Object translateRegressor(TranslationContext context){
		throw new UnsupportedOperationException();
	}

	public Object translateClassifier(TranslationContext context){
		throw new UnsupportedOperationException();
	}

	public JMethod createEvaluateRegressionMethod(JMethod evaluateMethod, TranslationContext context){
		M model = getModel();

		TargetField targetField = getSoleTargetField();

		JMethod evaluateRegressionMethod = createEvaluatorMethod("evaluateRegression", context);

		try {
			context.pushScope(new MethodScope(evaluateRegressionMethod));

			JInvocation methodInvocation = createEvaluatorMethodInvocation(evaluateMethod, context);

			JInvocation missingResultInvocation = context.staticInvoke(Collections.class, "singletonMap", targetField.getName(), JExpr._null());

			JClass regressionClazz = context.ref(Regression.class);

			if(Objects.equals(regressionClazz, (evaluateMethod.type()).erasure())){
				JVar regressionVar = context.declare(evaluateMethod.type(), "regression", methodInvocation);

				context._returnIf(regressionVar.eq(JExpr._null()), missingResultInvocation);

				context.add(context.staticInvoke(TargetUtil.class, "computeResult", targetField.getDataType(), regressionVar));

				context._return(context.staticInvoke(Collections.class, "singletonMap", targetField.getName(), regressionVar));
			} else

			{
				ValueBuilder valueBuilder = new ValueBuilder(context);

				JClass valueClazz = context.ref(Value.class);

				if(!Objects.equals(valueClazz, (evaluateMethod.type()).erasure())){
					JVar scoreVar = context.declare(evaluateMethod.type(), "score", methodInvocation);

					context._returnIf(scoreVar.eq(JExpr._null()), missingResultInvocation);

					valueBuilder.declare("value", context.getValueFactoryVariable().newValue(scoreVar));
				} else

				{
					valueBuilder.declare("value", methodInvocation);

					JVar valueVar = valueBuilder.getVariable();

					context._returnIf(valueVar.eq(JExpr._null()), missingResultInvocation);
				}

				Target target = targetField.getTarget();
				if(target != null){
					translateRegressorTarget(model, target, valueBuilder);
				}

				JInvocation resultInvocation = createRegressorResultInvocation(targetField, valueBuilder, context);

				context._return(context.staticInvoke(Collections.class, "singletonMap", targetField.getName(), resultInvocation));
			}
		} finally {
			context.popScope();
		}

		return evaluateRegressionMethod;
	}

	public JMethod createEvaluateMultiRegressionMethod(JMethod evaluateMethod, List<TargetField> targetFields, TranslationContext context){
		M model = getModel();

		JMethod evaluateRegressionMethod = createEvaluatorMethod("evaluateRegression", context);

		try {
			context.pushScope(new MethodScope(evaluateRegressionMethod));

			JInvocation methodInvocation = createEvaluatorMethodInvocation(evaluateMethod, context);

			JVar scoresVar = context.declare(Number[].class, "scores", methodInvocation);

			context._returnIf(scoresVar.eq(JExpr._null()), createMissingResultsInvocation(targetFields, context));

			JVar resultsVar = context.declare(context.genericRef(Map.class, String.class, Object.class), "results", context._new(LinkedHashMap.class));

			for(int i = 0; i < targetFields.size(); i++){
				TargetField targetField = targetFields.get(i);

				ValueBuilder valueBuilder = new ValueBuilder(context)
					.declare(IdentifierUtil.create("value", targetField.getName()), context.getValueFactoryVariable().newValue(scoresVar.component(JExpr.lit(i))));

				Target target = targetField.getTarget();
				if(target != null){
					translateRegressorTarget(model, target, valueBuilder);
				}

				JInvocation resultInvocation = createRegressorResultInvocation(targetField, valueBuilder, context);

				context.add(resultsVar.invoke("put").arg(targetField.getName()).arg(resultInvocation));
			}

			context._return(resultsVar);
		} finally {
			context.popScope();
		}

		return evaluateRegressionMethod;
	}

	public JMethod createEvaluateMultiRegressionMethod(Map<TargetField, JMethod> evaluateMethods, TranslationContext context){
		M model = getModel();

		JMethod evaluateRegressionMethod = createEvaluatorMethod("evaluateRegression", context);

		try {
			context.pushScope(new MethodScope(evaluateRegressionMethod));

			JDefinedClass argumentsClazz = ensureArgumentsType(context);

			EvaluationContextRef contextRef = context.getContextVariable();

			context.declare(argumentsClazz, Scope.VAR_ARGUMENTS, context._new(argumentsClazz, contextRef.getExpression()));

			JVar resultsVar = context.declare(context.genericRef(Map.class, String.class, Object.class), "results", context._new(LinkedHashMap.class));

			Collection<Map.Entry<TargetField, JMethod>> entries = evaluateMethods.entrySet();
			for(Map.Entry<TargetField, JMethod> entry : entries){
				TargetField targetField = entry.getKey();
				JMethod evaluateMethod = entry.getValue();

				JInvocation methodInvocation = createEvaluatorMethodInvocation(evaluateMethod, context);

				ValueBuilder valueBuilder = new ValueBuilder(context)
					.declare(IdentifierUtil.create("value", targetField.getName()), methodInvocation);

				JVar valueVar = valueBuilder.getVariable();

				JConditional ifStatement = (context.block())._if(valueVar.eq(JExpr._null()));

				JBlock thenBlock = ifStatement._then();

				thenBlock.add(resultsVar.invoke("put").arg(targetField.getName()).arg(JExpr._null()));

				JBlock elseBlock = ifStatement._else();

				try {
					context.pushScope(new Scope(elseBlock));

					Target target = targetField.getTarget();
					if(target != null){
						translateRegressorTarget(model, target, valueBuilder);
					}

					JInvocation resultInvocation = createRegressorResultInvocation(targetField, valueBuilder, context);

					context.add(resultsVar.invoke("put").arg(targetField.getName()).arg(resultInvocation));
				} finally {
					context.popScope();
				}
			}

			context._return(resultsVar);
		} finally {
			context.popScope();
		}

		return evaluateRegressionMethod;
	}

	public JMethod createEvaluateClassificationMethod(JMethod evaluateMethod, TranslationContext context){
		M model = getModel();

		TargetField targetField = getSoleTargetField();

		JMethod evaluateClassificationMethod = createEvaluatorMethod("evaluateClassification", context);

		try {
			context.pushScope(new MethodScope(evaluateClassificationMethod));

			JInvocation methodInvocation = createEvaluatorMethodInvocation(evaluateMethod, context);

			JClass voteClazz = context.ref(Vote.class);

			if(Objects.equals(voteClazz, (evaluateMethod.type()).erasure())){
				JVar voteVar = context.declare(voteClazz, "vote", methodInvocation);

				context._returnIf(voteVar.eq(JExpr._null()), context.staticInvoke(Collections.class, "singletonMap", context.constantFieldName(targetField.getName()), JExpr._null()));

				context.add(context.staticInvoke(TargetUtil.class, "computeResult", targetField.getDataType(), voteVar));

				context._return(context.staticInvoke(Collections.class, "singletonMap", context.constantFieldName(targetField.getName()), voteVar));
			} else

			{
				ClassificationBuilder classificationBuilder = new ClassificationBuilder(context)
					.declare("classification", methodInvocation);

				JVar classificationVar = classificationBuilder.getVariable();

				context._returnIf(classificationVar.eq(JExpr._null()), context.staticInvoke(Collections.class, "singletonMap", context.constantFieldName(targetField.getName()), JExpr._null()));

				classificationBuilder.computeResult(targetField.getDataType());

				context._return(context.staticInvoke(Collections.class, "singletonMap", context.constantFieldName(targetField.getName()), classificationBuilder));
			}
		} finally {
			context.popScope();
		}

		return evaluateClassificationMethod;
	}

	public JMethod createEvaluateMultiClassificationMethod(JMethod evaluateMethod, List<TargetField> targetFields, TranslationContext context){
		JMethod evaluateClassificationMethod = createEvaluatorMethod("evaluateClassification", context);

		try {
			context.pushScope(new MethodScope(evaluateClassificationMethod));

			JInvocation methodInvocation = createEvaluatorMethodInvocation(evaluateMethod, context);

			JVar scoresVar = context.declare(Number[].class, "scores", methodInvocation);

			context._returnIf(scoresVar.eq(JExpr._null()), createMissingResultsInvocation(targetFields, context));

			JVar resultsVar = context.declare(context.genericRef(Map.class, String.class, Object.class), "results", context._new(LinkedHashMap.class));

			ensureCreateValueMapMethod(context);

			JMethod createProbabilityDistributionMethod = ensureCreateProbabilityDistributionMethod(context);

			int offset = 0;

			for(TargetField targetField : targetFields){
				List<?> categories = targetField.getCategories();

				JInvocation valuesInvocation = createValueMapInvocation(categories, scoresVar, offset, context);

				JInvocation classificationInvocation = JExpr.invoke(createProbabilityDistributionMethod)
					.arg(valuesInvocation)
					.arg(PMMLObjectUtil.createExpression(targetField.getDataType(), context));

				context.add(resultsVar.invoke("put").arg(targetField.getName()).arg(classificationInvocation));

				offset += categories.size();
			}

			context._return(resultsVar);
		} finally {
			context.popScope();
		}

		return evaluateClassificationMethod;
	}

	public JMethod createEvaluateMultiClassificationMethod(Map<TargetField, JMethod> evaluateMethods, TranslationContext context){
		JMethod evaluateClassificationMethod = createEvaluatorMethod("evaluateClassification", context);

		try {
			context.pushScope(new MethodScope(evaluateClassificationMethod));

			JDefinedClass argumentsClazz = ensureArgumentsType(context);

			EvaluationContextRef contextRef = context.getContextVariable();

			context.declare(argumentsClazz, Scope.VAR_ARGUMENTS, context._new(argumentsClazz, contextRef.getExpression()));

			JVar resultsVar = context.declare(context.genericRef(Map.class, String.class, Object.class), "results", context._new(LinkedHashMap.class));

			Collection<Map.Entry<TargetField, JMethod>> entries = evaluateMethods.entrySet();
			for(Map.Entry<TargetField, JMethod> entry : entries){
				TargetField targetField = entry.getKey();
				JMethod evaluateMethod = entry.getValue();

				JInvocation methodInvocation = createEvaluatorMethodInvocation(evaluateMethod, context);

				ClassificationBuilder classificationBuilder = new ClassificationBuilder(context)
					.declare(IdentifierUtil.create("classification", targetField.getName()), methodInvocation);

				JVar classificationVar = classificationBuilder.getVariable();

				JConditional ifStatement = (context.block())._if(classificationVar.eq(JExpr._null()));

				JBlock thenBlock = ifStatement._then();

				thenBlock.add(resultsVar.invoke("put").arg(targetField.getName()).arg(JExpr._null()));

				JBlock elseBlock = ifStatement._else();

				try {
					context.pushScope(new Scope(elseBlock));

					classificationBuilder.computeResult(targetField.getDataType());

					context.add(resultsVar.invoke("put").arg(targetField.getName()).arg(classificationVar));
				} finally {
					context.popScope();
				}
			}

			context._return(resultsVar);
		} finally {
			context.popScope();
		}

		return evaluateClassificationMethod;
	}

	public FieldInfoMap getFieldInfos(Set<? extends PMMLObject> bodyObjects, TranslationContext context){
		PMML pmml = getPMML();
		M model = getModel();

		MiningSchema miningSchema = model.requireMiningSchema();

		Map<String, Field<?>> bodyFields = new HashMap<>();

		Visitor fieldResolver = new FieldResolver(){

			@Override
			public VisitorAction visit(PMMLObject object){

				if(bodyObjects.contains(object)){
					Model parent = (Model)getParent();

					Collection<Field<?>> fields = getFields();

					for(Field<?> field : fields){
						String name = field.requireName();

						Field<?> previousField = bodyFields.put(name, field);
						if((previousField != null) && (previousField != field)){
							throw new IllegalArgumentException(name);
						}
					}

					// XXX
					return VisitorAction.SKIP;
				}

				return super.visit(object);
			}
		};
		fieldResolver.applyTo(pmml);

		FieldInfoMap result = new FieldInfoMap();

		Set<String> names = ActiveFieldFinder.getFieldNames(bodyObjects.toArray(new PMMLObject[bodyObjects.size()]));
		for(String name : names){
			Field<?> field = bodyFields.get(name);

			result.create(field);
		}

		FunctionInvocationContext functionInvocationContext = new FunctionInvocationContext(){

			@Override
			public DefineFunction getDefineFunction(String name){
				return ModelTranslator.this.getDefineFunction(name);
			}
		};

		Collection<FieldInfo> fieldInfos = new ArrayList<>(result.values());
		for(FieldInfo fieldInfo : fieldInfos){
			enhanceFieldInfo(fieldInfo, miningSchema, bodyFields, result, functionInvocationContext);
		}

		return result;
	}

	public ArrayInfoMap getArrayInfos(){
		ArrayInfoMap result = new ArrayInfoMap();

		// XXX
		Pattern pattern = Pattern.compile("^(.+)\\_(\\d+)");

		Matcher matcher = null;

		List<InputField> inputFields = getInputFields();
		for(InputField inputField : inputFields){
			String name = inputField.getName();

			if(matcher == null){
				matcher = pattern.matcher(name);
			} else

			{
				matcher.reset(name);
			} // End if

			if(matcher.matches()){
				String arrayName = matcher.group(1);
				Integer arrayIndex = Integer.parseInt(matcher.group(2));

				DataField dataField = getDataField(name);

				ArrayInfo arrayInfo = result.get(arrayName);
				if(arrayInfo == null){
					arrayInfo = result.create(arrayName);
				}

				arrayInfo.setElement(arrayIndex, dataField);
			}
		}

		return result;
	}

	@Override
	public void setDefaultTargetType(TypeInfo defaultTargetType){
		super.setDefaultTargetType(defaultTargetType);

		resetResultFields();
	}

	public List<?> getTargetCategories(){
		M model = getModel();

		TargetField targetField = getSoleTargetField();

		List<?> categories = targetField.getCategories();
		if(categories == null){
			TargetCategoryFinder targetCategoryFinder = new TargetCategoryFinder();
			targetCategoryFinder.applyTo(model);

			categories = new ArrayList<>(targetCategoryFinder.getTargetCategories());
		}

		return categories;
	}

	private void inferDefaultTargetType(){
		M model = getModel();

		MiningFunction miningFunction = model.requireMiningFunction();
		switch(miningFunction){
			case CLASSIFICATION:
				break;
			default:
				return;
		}

		if(hasSoleTargetField()){
			TargetField targetField = getSoleTargetField();

			if(targetField.isDefault()){
				List<?> categories = getTargetCategories();

				DataType dataType = TypeUtil.getDataType(categories);

				setDefaultTargetType(new SimpleTypeInfo(OpType.CATEGORICAL, dataType));
			}
		}
	}

	protected void declareArrayFields(Collection<ArrayInfo> arrayInfos){
		PMML pmml = getPMML();

		DataDictionary dataDictionary = pmml.requireDataDictionary();

		for(ArrayInfo arrayInfo : arrayInfos){
			DataField dataField = new DataField(arrayInfo.getName(), arrayInfo.getOpType(), arrayInfo.getDataType());

			dataDictionary.addDataFields(dataField);
		}

		try {
			java.lang.reflect.Field dataFieldsField = PMMLManager.class.getDeclaredField("dataFields");
			if(!dataFieldsField.isAccessible()){
				dataFieldsField.setAccessible(true);
			}

			dataFieldsField.set(this, ImmutableMap.copyOf(IndexableUtil.buildMap(dataDictionary.getDataFields())));
		} catch(ReflectiveOperationException roe){
			throw new RuntimeException(roe);
		}
	}

	static
	public void checkSoleTargetField(Model model){
		MiningSchema miningSchema = model.requireMiningSchema();

		if(miningSchema.hasMiningFields()){
			List<MiningField> miningFields = miningSchema.getMiningFields();

			List<MiningField> targetMiningFields = new ArrayList<>();

			for(MiningField miningField : miningFields){
				MiningField.UsageType usageType = miningField.getUsageType();

				switch(usageType){
					case TARGET:
						break;
					default:
						continue;
				}

				targetMiningFields.add(miningField);
			}

			if(targetMiningFields.size() > 1){
				throw new UnsupportedElementListException(targetMiningFields);
			}
		}
	}

	static
	public <V extends Number> ValueFactory<V> getValueFactory(Model model){
		MathContext mathContext = model.getMathContext();

		switch(mathContext){
			case FLOAT:
			case DOUBLE:
				ValueFactoryFactory valueFactoryFactory = ValueFactoryFactory.newInstance();

				// XXX
				return (ValueFactory)valueFactoryFactory.newValueFactory(mathContext);
			default:
				throw new UnsupportedAttributeException(model, mathContext);
		}
	}

	static
	public Class<? extends Number> getJavaType(Model model){
		MathContext mathContext = model.getMathContext();

		switch(mathContext){
			case FLOAT:
				return Float.class;
			case DOUBLE:
				return Double.class;
			default:
				throw new UnsupportedAttributeException(model, mathContext);
		}
	}

	static
	public void translateRegressorTarget(Model model, Target target, ValueBuilder valueBuilder){
		MathContext mathContext = model.getMathContext();

		if(target.hasTargetValues()){
			List<TargetValue> targetValues = target.getTargetValues();

			throw new UnsupportedElementListException(targetValues);
		}

		Number min = target.getMin();
		Number max = target.getMax();

		if(min != null || max != null){

			if(min == null){
				min = Double.NEGATIVE_INFINITY;
			} // End if

			if(max == null){
				max = Double.POSITIVE_INFINITY;
			}

			valueBuilder.update("restrict", min, max);
		}

		Number rescaleFactor = target.getRescaleFactor();
		if(rescaleFactor != null && rescaleFactor.doubleValue() != 1d){
			valueBuilder.update("multiply", rescaleFactor);
		}

		Number rescaleConstant = target.getRescaleConstant();
		if(rescaleConstant != null && rescaleConstant.doubleValue() != 0d){
			valueBuilder.update("add", rescaleConstant);
		}

		Target.CastInteger castInteger = target.getCastInteger();
		if(castInteger != null){

			switch(castInteger){
				case ROUND:
					valueBuilder.update("round");
					break;
				case CEILING:
					valueBuilder.update("ceiling");
					break;
				case FLOOR:
					valueBuilder.update("floor");
					break;
				default:
					throw new UnsupportedAttributeException(target, castInteger);
			}
		}

		List<Target> targets = (model.getTargets()).requireTargets();

		boolean result = targets.remove(target);
		if(!result){
			throw new IllegalArgumentException();
		} // End if

		if(targets.isEmpty()){
			model.setTargets(null);
		}
	}

	static
	public JInvocation createRegressorResultInvocation(TargetField targetField, ValueBuilder valueBuilder, TranslationContext context){
		JVar valueVar = valueBuilder.getVariable();

		return context.staticInvoke(TypeUtil.class, "cast", targetField.getDataType(), valueVar.invoke("getValue"));
	}

	static
	public JMethod createEvaluatorMethod(String name, TranslationContext context){
		JDefinedClass owner = context.getOwner();

		JMethod method = owner.method(Modifiers.PUBLIC_FINAL, context.genericRef(Map.class, String.class, context.wildcard()), name);
		method.annotate(Override.class);

		JTypeVar numberTypeVar = method.generify(MethodScope.TYPEVAR_NUMBER, Number.class);

		method.param(context.genericRef(ValueFactory.class, numberTypeVar), Scope.VAR_VALUEFACTORY);
		method.param(EvaluationContext.class, Scope.VAR_CONTEXT);

		return method;
	}

	static
	public JMethod createEvaluatorMethod(Class<?> type, PMMLObject object, boolean withValueFactory, TranslationContext context){
		return createEvaluatorMethod(type, IdentifierUtil.create("evaluate" + (object.getClass()).getSimpleName(), object), withValueFactory, context);
	}

	static
	public JMethod createEvaluatorMethod(Class<?> type, List<? extends PMMLObject> objects, boolean withValueFactory, TranslationContext context){
		PMMLObject object = Iterables.getFirst(objects, null);

		return createEvaluatorMethod(type, IdentifierUtil.create("evaluate" + (object.getClass()).getSimpleName() + "List", object), withValueFactory, context);
	}

	static
	private JMethod createEvaluatorMethod(Class<?> type, String name, boolean withValueFactory, TranslationContext context){
		JDefinedClass owner = context.getOwner();

		JMethod method = owner.method(Modifiers.PRIVATE_STATIC_FINAL, type, name);

		if(withValueFactory){
			JTypeVar numberTypeVar = method.generify(MethodScope.TYPEVAR_NUMBER, Number.class);

			TypeVariable<?>[] typeVariables = type.getTypeParameters();
			if(typeVariables.length == 1){
				method.type(context.genericRef(type, numberTypeVar));
			} else

			if(typeVariables.length == 2){
				method.type(context.genericRef(type, Object.class, numberTypeVar));
			}

			method.param(context.genericRef(ValueFactory.class, numberTypeVar), Scope.VAR_VALUEFACTORY);
		}

		method.param(ensureArgumentsType(context), Scope.VAR_ARGUMENTS);

		return method;
	}

	static
	public JInvocation createEvaluatorMethodInvocation(JMethod method, TranslationContext context){
		JInvocation invocation = JExpr.invoke(method);

		List<JVar> params = method.params();
		for(JVar param : params){
			String name = param.name();

			JExpression arg;

			switch(name){
				case Scope.VAR_ARGUMENTS:
					try {
						arg = (context.getArgumentsVariable()).getExpression();
					} catch(IllegalArgumentException iae){
						arg = context._new(ensureArgumentsType(context), (context.getContextVariable()).getExpression());
					}
					break;
				case Scope.VAR_CONTEXT:
					arg = (context.getContextVariable()).getExpression();
					break;
				case Scope.VAR_VALUEFACTORY:
					arg = (context.getValueFactoryVariable()).getExpression();
					break;
				default:
					throw new IllegalArgumentException(name);
			}

			invocation = invocation.arg(arg);
		}

		return invocation;
	}

	static
	public JDefinedClass ensureArgumentsType(TranslationContext context){
		JDefinedClass owner = context.getOwner(JavaModel.class);

		JDefinedClass argumentsClazz = JCodeModelUtil.getNestedClass(owner, "Arguments");
		if(argumentsClazz != null){
			return argumentsClazz;
		}

		argumentsClazz = PMMLObjectUtil.createMemberClass(Modifiers.PUBLIC_STATIC_FINAL, "Arguments", context);

		JFieldVar contextVar = argumentsClazz.field(Modifiers.PRIVATE, EvaluationContext.class, "context");

		JMethod constructor = argumentsClazz.constructor(Modifiers.PUBLIC);

		JVar contextParam = constructor.param(EvaluationContext.class, "context");

		JBlock block = constructor.body();

		block.assign(JExpr.refthis(contextVar.name()), contextParam);

		return argumentsClazz;
	}

	static
	public JDefinedClass ensureFunctionalInterface(Class<?> returnType, TranslationContext context){
		JDefinedClass owner = context.getOwner(JavaModel.class);

		JDefinedClass funcInterface = JCodeModelUtil.getNestedClass(owner, "JavaModelFunction");
		if(funcInterface != null){
			return funcInterface;
		}

		try {
			funcInterface = owner._interface("JavaModelFunction");
		} catch(JClassAlreadyExistsException jcaee){
			throw new IllegalArgumentException(jcaee);
		}

		funcInterface.annotate(FunctionalInterface.class);

		JClass argumentsClazz = ensureArgumentsType(context);

		JMethod method = funcInterface.method(Modifiers.PUBLIC_ABSTRACT, returnType, "apply");

		method.param(argumentsClazz, "arguments");

		return funcInterface;
	}

	static
	public JMethod ensureCreateValueMapMethod(TranslationContext context){
		JDefinedClass owner = context.getOwner(JavaModel.class);

		JMethod method = JCodeModelUtil.getMethod(owner, "createValueMap");
		if(method != null){
			return method;
		}

		method = owner.method(Modifiers.PRIVATE_STATIC_FINAL, void.class, "createValueMap");

		JTypeVar numberTypeVar = method.generify(MethodScope.TYPEVAR_NUMBER, Number.class);

		JClass valueMapClazz = context.genericRef(ValueMap.class, Object.class, numberTypeVar);

		method.type(valueMapClazz);

		JVar valueFactoryParam = method.param(context.genericRef(ValueFactory.class, numberTypeVar), Scope.VAR_VALUEFACTORY);
		JVar categoriesParam = method.param(context.genericRef(List.class, context.wildcard()), "categories");
		JVar scoresParam = method.param(Number[].class, "scores");
		JVar offsetParam = method.param(int.class, "offset");

		JBlock block = method.body();

		JVar resultVar = block.decl(valueMapClazz, "result", context._new(ValueMap.class, JExpr.lit(2).mul(categoriesParam.invoke("size"))));

		JForLoop forLoop = block._for();

		JVar loopVar = forLoop.init(context._ref(int.class), "i", JExpr.lit(0));
		forLoop.test(loopVar.lt(categoriesParam.invoke("size")));
		forLoop.update(loopVar.incr());

		JBlock forBlock = forLoop.body();

		JVar categoryVar = forBlock.decl(context.ref(Object.class), "category", categoriesParam.invoke("get").arg(loopVar));
		JVar scoreVar = forBlock.decl(context.ref(Number.class), "score", scoresParam.component(offsetParam.plus(loopVar)));

		JInvocation valueInvocation = valueFactoryParam.invoke("newValue").arg(scoreVar);

		forBlock.add(resultVar.invoke("put").arg(categoryVar).arg(valueInvocation));

		block._return(resultVar);

		return method;
	}

	static
	public JMethod ensureCreateProbabilityDistributionMethod(TranslationContext context){
		JDefinedClass owner = context.getOwner(JavaModel.class);

		JMethod method = JCodeModelUtil.getMethod(owner, "createProbabilityDistribution");
		if(method != null){
			return method;
		}

		method = owner.method(Modifiers.PRIVATE_STATIC_FINAL, void.class, "createProbabilityDistribution");

		JTypeVar numberTypeVar = method.generify(MethodScope.TYPEVAR_NUMBER, Number.class);

		JClass classificationClazz = context.genericRef(Classification.class, Object.class, numberTypeVar);

		method.type(classificationClazz);

		JVar valuesParam = method.param(context.genericRef(ValueMap.class, Object.class, numberTypeVar), "values");
		JVar dataTypeParam = method.param(DataType.class, "dataType");

		JBlock block = method.body();

		JVar resultVar = block.decl(classificationClazz, "result", context._new(ProbabilityDistribution.class, valuesParam));

		block.add(context.staticInvoke(TargetUtil.class, "computeResult", dataTypeParam, resultVar));

		block._return(resultVar);

		return method;
	}

	static
	public JMethod ensureCreateVoteMethod(TranslationContext context){
		JCodeModel codeModel = context.getCodeModel();

		JDefinedClass owner = context.getOwner(JavaModel.class);

		JMethod method = JCodeModelUtil.getMethod(owner, "createVote");
		if(method != null){
			return method;
		}

		JClass voteClazz = context.ref(Vote.class);

		method = owner.method(Modifiers.PRIVATE_STATIC_FINAL, voteClazz, "createVote");

		JVar scoreParam = method.param(Object.class, "score");

		JDefinedClass voteImplClazz = codeModel.anonymousClass(voteClazz);

		JMethod computeResultMethod = voteImplClazz.method(Modifiers.PROTECTED, void.class, "computeResult");
		computeResultMethod.annotate(Override.class);

		JVar dataTypeParam = computeResultMethod.param(DataType.class, "dataType");

		JBlock computeResultBlock = computeResultMethod.body();

		computeResultBlock.invoke("setResult").arg(context.staticInvoke(TypeUtil.class, "parseOrCast", dataTypeParam, scoreParam));

		JBlock block = method.body();

		block._return(JExpr._new(voteImplClazz));

		return method;
	}

	static
	public JMethod ensureCreateMissingResultsMethod(TranslationContext context){
		JDefinedClass owner = context.getOwner(JavaModel.class);

		JMethod method = JCodeModelUtil.getMethod(owner, "createMissingResults");
		if(method != null){
			return method;
		}

		JClass resultsClazz = context.genericRef(Map.class, String.class, Object.class);

		method = owner.method(Modifiers.PRIVATE_STATIC_FINAL, resultsClazz, "createMissingResults");

		JVar namesParam = method.varParam(String.class, "names");

		JBlock block = method.body();

		JVar resultVar = block.decl(resultsClazz, "result", context._new(LinkedHashMap.class));

		JForLoop forLoop = block._for();

		JVar loopVar = forLoop.init(context._ref(int.class), "i", JExpr.lit(0));
		forLoop.test(loopVar.lt(namesParam.ref("length")));
		forLoop.update(loopVar.incr());

		JBlock forBlock = forLoop.body();

		JVar nameVar = forBlock.decl(context.ref(String.class), "name", namesParam.component(loopVar));

		forBlock.add(resultVar.invoke("put").arg(nameVar).arg(JExpr._null()));

		block._return(resultVar);

		return method;
	}

	static
	public JInvocation createValueMapInvocation(List<?> categories, JVar scoresVar, int offset, TranslationContext context){
		JMethod createValueMapMethod = ensureCreateValueMapMethod(context);

		ValueFactoryRef valueFactoryRef = context.getValueFactoryVariable();

		JDirectInitializer codeInitializer = new JDirectInitializer(context);

		JFieldVar categoriesVar = codeInitializer.initTargetCategories(IdentifierUtil.create("categories", categories), categories);

		JInvocation result = JExpr.invoke(createValueMapMethod)
			.arg(valueFactoryRef.getExpression())
			.arg(categoriesVar)
			.arg(scoresVar)
			.arg(JExpr.lit(offset));

		return result;
	}

	static
	public JInvocation createMissingResultsInvocation(List<TargetField> targetFields, TranslationContext context){
		JMethod createMissingResultsMethod = ensureCreateMissingResultsMethod(context);

		JInvocation result = JExpr.invoke(createMissingResultsMethod);

		for(TargetField targetField : targetFields){
			result.arg(targetField.getName());
		}

		return result;
	}

	static
	private void enhanceFieldInfo(FieldInfo fieldInfo, MiningSchema miningSchema, Map<String, Field<?>> bodyFields, FieldInfoMap fieldInfos, FunctionInvocationContext context){
		Field<?> field = fieldInfo.getField();

		if(field instanceof DerivedField){
			DerivedField derivedField = (DerivedField)field;

			Expression expression = derivedField.requireExpression();

			FunctionInvocation functionInvocation = FunctionInvocationUtil.match(expression, context);

			if(functionInvocation instanceof FunctionInvocation.Ref){
				FunctionInvocation.Ref ref = (FunctionInvocation.Ref)functionInvocation;

				String fieldName = ref.getField();

				FieldInfo refFieldInfo = fieldInfos.get(fieldName);
				if(refFieldInfo == null){
					Field<?> refField = bodyFields.get(fieldName);

					refFieldInfo = fieldInfos.create(refField);

					enhanceFieldInfo(refFieldInfo, miningSchema, bodyFields, fieldInfos, context);
				}

				fieldInfo.setRef(refFieldInfo);

				functionInvocation = null;
			}

			fieldInfo.setFunctionInvocation(functionInvocation);
		}
	}
}