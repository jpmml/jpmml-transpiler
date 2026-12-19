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
package org.jpmml.translator.regression;

import java.util.HashSet;
import java.util.List;

import com.google.common.collect.Iterables;
import com.sun.codemodel.JMethod;
import org.dmg.pmml.PMML;
import org.dmg.pmml.regression.RegressionModel;
import org.dmg.pmml.regression.RegressionTable;
import org.jpmml.model.UnsupportedElementException;
import org.jpmml.translator.FieldInfoMap;
import org.jpmml.translator.TranslationContext;

public class SoleTargetRegressionModelTranslator extends RegressionModelTranslator {

	public SoleTargetRegressionModelTranslator(PMML pmml, RegressionModel regressionModel){
		super(pmml, regressionModel);

		if(!hasSoleTargetField()){
			throw new UnsupportedElementException(regressionModel);
		}
	}

	@Override
	public JMethod translateRegressor(TranslationContext context){
		RegressionModel regressionModel = getModel();

		List<RegressionTable> regressionTables = regressionModel.getRegressionTables();

		FieldInfoMap fieldInfos = getFieldInfos(new HashSet<>(regressionTables), context);

		RegressionTable regressionTable = Iterables.getOnlyElement(regressionTables);

		return translateRegressor(regressionTable, fieldInfos, context);
	}

	@Override
	public JMethod translateClassifier(TranslationContext context){
		RegressionModel regressionModel = getModel();

		List<RegressionTable> regressionTables = regressionModel.getRegressionTables();

		FieldInfoMap fieldInfos = getFieldInfos(new HashSet<>(regressionTables), context);

		return translateClassifier(regressionTables, fieldInfos, context);
	}
}