/*
 * Copyright (c) 2026 Villu Ruusmann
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

import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import org.dmg.pmml.ComplexArray;
import org.dmg.pmml.False;
import org.dmg.pmml.HasFieldReference;
import org.dmg.pmml.Predicate;
import org.dmg.pmml.SimplePredicate;
import org.dmg.pmml.SimpleSetPredicate;
import org.dmg.pmml.True;

public class PredicateUtil {

	private PredicateUtil(){
	}

	static
	public boolean hasFieldReference(Predicate predicate, String fieldName){

		if(predicate instanceof HasFieldReference){
			HasFieldReference<?> hasFieldReference = (HasFieldReference<?>)predicate;

			return Objects.equals(hasFieldReference.requireField(), fieldName);
		}

		return false;
	}

	static
	public boolean isMissingInvariant(Predicate predicate){

		if(predicate instanceof SimplePredicate){
			SimplePredicate simplePredicate = (SimplePredicate)predicate;

			SimplePredicate.Operator operator = simplePredicate.requireOperator();
			switch(operator){
				case IS_MISSING:
				case IS_NOT_MISSING:
					return true;
				default:
					return false;
			}
		} else

		if((predicate instanceof True) || (predicate instanceof False)){
			return true;
		} else

		{
			return false;
		}
	}


	static
	public boolean isComplementary(Predicate left, Predicate right){

		if((left instanceof SimplePredicate) && (right instanceof SimplePredicate)){
			SimplePredicate leftPredicate = (SimplePredicate)left;
			SimplePredicate rightPredicate = (SimplePredicate)right;

			if(!Objects.equals(leftPredicate.requireField(), rightPredicate.requireField())){
				return false;
			}

			SimplePredicate.Operator leftOperator = leftPredicate.requireOperator();
			SimplePredicate.Operator rightOperator = rightPredicate.requireOperator();

			switch(leftOperator){
				case EQUAL:
				case NOT_EQUAL:
				case LESS_THAN:
				case LESS_OR_EQUAL:
				case GREATER_THAN:
				case GREATER_OR_EQUAL:
					{
						if(negate(leftOperator) != rightOperator){
							return false;
						}
					}
					break;
				default:
					return false;
			}

			return Objects.equals(leftPredicate.requireValue(), rightPredicate.requireValue());
		} else

		{
			return false;
		}
	}


	static
	public SimplePredicate.Operator negate(SimplePredicate.Operator operator){

		switch(operator){
			case EQUAL:
				return SimplePredicate.Operator.NOT_EQUAL;
			case NOT_EQUAL:
				return SimplePredicate.Operator.EQUAL;
			case LESS_THAN:
				return SimplePredicate.Operator.GREATER_OR_EQUAL;
			case LESS_OR_EQUAL:
				return SimplePredicate.Operator.GREATER_THAN;
			case GREATER_THAN:
				return SimplePredicate.Operator.LESS_OR_EQUAL;
			case GREATER_OR_EQUAL:
				return SimplePredicate.Operator.LESS_THAN;
			default:
				throw new IllegalArgumentException();
		}
	}


	static
	public boolean isDisjoint(Predicate left, Predicate right){

		if((left instanceof HasFieldReference) && (right instanceof HasFieldReference)){
			HasFieldReference<?> leftHasFieldReference = (HasFieldReference<?>)left;
			HasFieldReference<?> rightHasFieldReference = (HasFieldReference<?>)right;

			if(!Objects.equals(leftHasFieldReference.requireField(), rightHasFieldReference.requireField())){
				return false;
			}

			Set<?> leftValues = getValues(left);
			Set<?> rightValues = getValues(right);

			if(leftValues == null || rightValues == null){
				return false;
			}

			return Collections.disjoint(leftValues, rightValues);
		} else

		{
			return false;
		}
	}


	static
	private Set<?> getValues(Predicate predicate){

		if(predicate instanceof SimplePredicate){
			SimplePredicate simplePredicate = (SimplePredicate)predicate;

			SimplePredicate.Operator operator = simplePredicate.requireOperator();
			switch(operator){
				case EQUAL:
					return Collections.singleton(simplePredicate.requireValue());
				default:
					return null;
			}
		} else

		if(predicate instanceof SimpleSetPredicate){
			SimpleSetPredicate simpleSetPredicate = (SimpleSetPredicate)predicate;

			SimpleSetPredicate.BooleanOperator booleanOperator = simpleSetPredicate.requireBooleanOperator();
			switch(booleanOperator){
				case IS_IN:
					{
						ComplexArray complexArray = (ComplexArray)simpleSetPredicate.requireArray();

						return new HashSet<>(complexArray.getValue());
					}
				default:
					return null;
			}
		} else

		{
			return null;
		}
	}
}
