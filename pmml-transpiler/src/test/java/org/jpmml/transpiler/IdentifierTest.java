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
package org.jpmml.transpiler;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.sun.codemodel.JCodeModel;
import com.sun.codemodel.writer.SingleStreamCodeWriter;
import org.dmg.pmml.DataDictionary;
import org.dmg.pmml.DataField;
import org.dmg.pmml.DataType;
import org.dmg.pmml.Header;
import org.dmg.pmml.MiningField;
import org.dmg.pmml.MiningFunction;
import org.dmg.pmml.MiningSchema;
import org.dmg.pmml.Model;
import org.dmg.pmml.OpType;
import org.dmg.pmml.PMML;
import org.dmg.pmml.Predicate;
import org.dmg.pmml.True;
import org.dmg.pmml.mining.MiningModel;
import org.dmg.pmml.mining.Segment;
import org.dmg.pmml.mining.Segmentation;
import org.dmg.pmml.regression.NumericPredictor;
import org.dmg.pmml.regression.RegressionModel;
import org.dmg.pmml.regression.RegressionTable;
import org.jpmml.model.ReflectionUtil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class IdentifierTest {

	@Test
	public void translate() throws Exception {
		PMML firstPmml = createPMML();
		PMML secondPmml = createPMML();

		assertNotSame(firstPmml, secondPmml);
		assertTrue(ReflectionUtil.equals(firstPmml, secondPmml));

		String firstJavaCode = translate(firstPmml);
		String secondJavaCode = translate(secondPmml);

		assertTrue(firstJavaCode.contains("public class PMML$1" + "\n"));

		assertEquals(firstJavaCode, secondJavaCode);
	}

	static
	private String translate(PMML pmml) throws IOException {
		JCodeModel codeModel = TranspilerUtil.translate(pmml, null);

		try(ByteArrayOutputStream os = new ByteArrayOutputStream()){
			codeModel.build(new SingleStreamCodeWriter(os));

			return os.toString(StandardCharsets.UTF_8.name());
		}
	}

	static
	private PMML createPMML(){
		DataDictionary dataDictionary = new DataDictionary()
			.addDataFields(
				new DataField("x", OpType.CONTINUOUS, DataType.DOUBLE),
				new DataField("y", OpType.CONTINUOUS, DataType.DOUBLE)
			);

		Segmentation segmentation = new Segmentation(Segmentation.MultipleModelMethod.SELECT_FIRST, null);

		for(int i = 0; i < 10; i++){
			Predicate predicate = True.INSTANCE;
			Model model = createRegressionModel(i);

			Segment segment = new Segment(predicate, model);

			segmentation.addSegments(segment);
		}

		MiningSchema miningSchema = createMiningSchema();

		MiningModel miningModel = new MiningModel(MiningFunction.REGRESSION, miningSchema)
			.setSegmentation(segmentation);

		PMML pmml = new PMML("4.4", new Header(), dataDictionary)
			.addModels(miningModel);

		return pmml;
	}

	static
	private RegressionModel createRegressionModel(int i){
		RegressionTable regressionTable = new RegressionTable(i)
			.addNumericPredictors(new NumericPredictor("x", i));

		MiningSchema miningSchema = createMiningSchema();

		RegressionModel regressionModel = new RegressionModel(MiningFunction.REGRESSION, miningSchema, null)
			.addRegressionTables(regressionTable);

		return regressionModel;
	}

	static
	private MiningSchema createMiningSchema(){
		MiningSchema miningSchema = new MiningSchema()
			.addMiningFields(
				new MiningField("x"),
				new MiningField("y")
					.setUsageType(MiningField.UsageType.TARGET)
			);

		return miningSchema;
	}
}