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

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.sun.codemodel.JClass;
import com.sun.codemodel.JDefinedClass;
import com.sun.codemodel.JFieldVar;
import com.sun.codemodel.JStatement;
import org.jpmml.evaluator.JavaExpression;
import org.jpmml.evaluator.java.JavaModel;

abstract
public class JClassInitializer {

	private TranslationContext context = null;


	JClassInitializer(TranslationContext context){
		setContext(context);
	}

	abstract
	public void add(JStatement statement);

	abstract
	public JFieldVar initNumberList(String name, Class<? extends Number> clazz, List<? extends Number> values);

	abstract
	public JFieldVar initNumberArray(String name, Class<? extends Number> clazz, Number[] values);

	abstract
	public JFieldVar initNumberArrayList(String name, Class<? extends Number> clazz, List<Number[]> elements);

	abstract
	public JFieldVar initNumberMatrix(String name, Class<? extends Number> clazz, Number[][] values, int length);

	abstract
	public JFieldVar initNumberMatrixList(String name, Class<? extends Number> clazz, List<Number[][]> elements, int length);

	public TranslationContext getContext(){
		return this.context;
	}

	private void setContext(TranslationContext context){
		this.context = Objects.requireNonNull(context);
	}

	static
	protected JFieldVar createConstant(String name, JClass type, TranslationContext context){
		JDefinedClass owner = getResourceOwner(context);

		return owner.field(Modifiers.PRIVATE_STATIC_FINAL, type, name);
	}

	static
	protected JFieldVar createListConstant(String name, JClass elementType, TranslationContext context){
		JDefinedClass owner = getResourceOwner(context);

		return owner.field(Modifiers.PRIVATE_STATIC_FINAL, context.genericRef(List.class, elementType), name);
	}

	static
	protected JFieldVar createMapConstant(String name, JClass keyType, JClass valueType, TranslationContext context){
		JDefinedClass owner = getResourceOwner(context);

		return owner.field(Modifiers.PRIVATE_STATIC_FINAL, context.genericRef(Map.class, keyType, valueType), name);
	}

	static
	protected JDefinedClass getResourceOwner(TranslationContext context){

		try {
			return context.getOwner(JavaExpression.class);
		} catch(IllegalArgumentException iae){
			return context.getOwner(JavaModel.class);
		}
	}

	static
	protected Number toNumber(Class<? extends Number> clazz, Number value){

		if(Objects.equals(Integer.class, clazz)){
			return value.intValue();
		} else

		if(Objects.equals(Float.class, clazz)){
			return value.floatValue();
		} else

		if(Objects.equals(Double.class, clazz)){
			return value.doubleValue();
		} else

		{
			throw new IllegalArgumentException();
		}
	}

	static
	protected Number[] toNumbers(Class<? extends Number> clazz, Number[] values){
		return Arrays.stream(values)
			.map(value -> toNumber(clazz, value))
			.toArray(Number[]::new);
	}
}