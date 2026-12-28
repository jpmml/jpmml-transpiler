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

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.sun.codemodel.JArray;
import com.sun.codemodel.JBlock;
import com.sun.codemodel.JClass;
import com.sun.codemodel.JDefinedClass;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JExpression;
import com.sun.codemodel.JFieldVar;
import com.sun.codemodel.JMethod;
import com.sun.codemodel.JStatement;
import com.sun.codemodel.JType;

public class JDirectInitializer extends JClassInitializer {

	public JDirectInitializer(TranslationContext context){
		super(context);
	}

	@Override
	public void add(JStatement statement){
		TranslationContext context = getContext();

		JDefinedClass owner = context.getOwner();

		JBlock init = owner.init();

		init.add(statement);
	}

	public JFieldVar initLambdas(String name, JClass type, List<JMethod> methods){
		TranslationContext context = getContext();

		JFieldVar constant = createListConstant(name, type, context);

		JExpression[] lambdas = methods.stream()
			.map(method -> JExpr.direct(formatLambda(method)))
			.toArray(JExpression[]::new);

		constant.init(context.staticInvoke(Arrays.class, "asList", (Object[])lambdas));

		return constant;
	}

	public JFieldVar initTargetCategories(String name, List<?> categories){
		TranslationContext context = getContext();

		JFieldVar constant = createListConstant(name, context.ref(Object.class), context);

		JExpression[] literals = categories.stream()
			.map(category -> PMMLObjectUtil.createExpression(category, context))
			.toArray(JExpression[]::new);

		constant.init(context.staticInvoke(Arrays.class, "asList", (Object[])literals));

		return constant;
	}

	public JFieldVar initMap(String name, Map<?, ?> map){
		TranslationContext context = getContext();

		Class<?> keyClazz = JResourceInitializer.getValueClass(map.keySet());
		Class<?> valueClazz = JResourceInitializer.getValueClass(map.values());

		JFieldVar constant = createMapConstant(name, context.ref(keyClazz), context.ref(valueClazz), context);

		constant.init(context._new(LinkedHashMap.class));

		JDefinedClass owner = getResourceOwner(context);

		JBlock init = owner.init();

		Collection<? extends Map.Entry<?, ?>> entries = map.entrySet();
		for(Map.Entry<?, ?> entry : entries){
			init.add(constant.invoke("put").arg(PMMLObjectUtil.createExpression(entry.getKey(), context)).arg(PMMLObjectUtil.createExpression(entry.getValue(), context)));
		}

		return constant;
	}

	@Override
	public JFieldVar initNumberList(String name, Class<? extends Number> clazz, List<? extends Number> values){
		TranslationContext context = getContext();

		JClass type = context.ref(clazz);

		JFieldVar constant = createListConstant(name, type, context);

		JArray array = createNumberArray(type, toNumbers(clazz, values.toArray(new Number[values.size()])), context);

		constant.init(context.staticInvoke(Arrays.class, "asList", array));

		return constant;
	}

	@Override
	public JFieldVar initNumberArray(String name, Class<? extends Number> clazz, Number[] values){
		TranslationContext context = getContext();

		JClass type = context.ref(clazz);

		JFieldVar constant = createConstant(name, type.array(), context);

		JArray array = createNumberArray(type, toNumbers(clazz, values), context);

		constant.init(array);

		return constant;
	}

	@Override
	public JFieldVar initNumberArrayList(String name, Class<? extends Number> clazz, List<Number[]> elements){
		TranslationContext context = getContext();

		JClass type = (context.ref(clazz)).array();

		JFieldVar constant = createListConstant(name, type, context);

		JArray array = JExpr.newArray(type);

		for(Number[] element : elements){
			array.add(createNumberArray(type.elementType(), toNumbers(clazz, element), context));
		}

		constant.init(context.staticInvoke(Arrays.class, "asList", array));

		return constant;
	}

	@Override
	public JFieldVar initNumberMatrix(String name, Class<? extends Number> clazz, Number[][] values, int length){
		TranslationContext context = getContext();

		JClass type = (context.ref(clazz)).array().array();

		JFieldVar constant = createConstant(name, type, context);

		JArray array = JExpr.newArray(type.elementType());

		for(Number[] row : values){

			if(row.length != length){
				throw new IllegalArgumentException();
			}

			array.add(createNumberArray((type.elementType()).elementType(), toNumbers(clazz, row), context));
		}

		constant.init(array);

		return constant;
	}

	@Override
	public JFieldVar initNumberMatrixList(String name, Class<? extends Number> clazz, List<Number[][]> elements, int length){
		TranslationContext context = getContext();

		JClass type = (context.ref(clazz)).array().array();

		JFieldVar constant = createListConstant(name, type, context);

		JArray array = JExpr.newArray(type);

		for(Number[][] element : elements){
			JArray matrixArray = JExpr.newArray(type.elementType());

			for(Number[] row : element){

				if(row.length != length){
					throw new IllegalArgumentException();
				}

				matrixArray.add(createNumberArray((type.elementType()).elementType(), toNumbers(clazz, row), context));
			}

			array.add(matrixArray);
		}

		constant.init(context.staticInvoke(Arrays.class, "asList", array));

		return constant;
	}

	static
	private JArray createNumberArray(JType type, Number[] values, TranslationContext context){
		JArray result = JExpr.newArray(type);

		for(Number value : values){
			result.add(PMMLObjectUtil.createExpression(value, context));
		}

		return result;
	}

	static
	private String formatLambda(JMethod method){
		JDefinedClass outer;

		try {
			Field field = JMethod.class.getDeclaredField("outer");
			if(!field.isAccessible()){
				field.setAccessible(true);
			}

			outer = (JDefinedClass)field.get(method);
		} catch(ReflectiveOperationException roe){
			throw new RuntimeException(roe);
		}

		return outer.name() + "::" + method.name();
	}
}