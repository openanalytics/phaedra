package eu.openanalytics.phaedra.calculation;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.script.ScriptException;

import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.window.Window;
import org.eclipse.swt.widgets.Shell;

import eu.openanalytics.phaedra.base.event.ModelEvent;
import eu.openanalytics.phaedra.base.event.ModelEventService;
import eu.openanalytics.phaedra.base.event.ModelEventType;
import eu.openanalytics.phaedra.base.scripting.api.ScriptService;
import eu.openanalytics.phaedra.base.security.SecurityService;
import eu.openanalytics.phaedra.base.security.model.Permissions;
import eu.openanalytics.phaedra.base.util.misc.EclipseLog;
import eu.openanalytics.phaedra.calculation.formula.FormulaService;
import eu.openanalytics.phaedra.calculation.formula.model.CalculationFormula;
import eu.openanalytics.phaedra.calculation.formula.model.FormulaRuleset;
import eu.openanalytics.phaedra.calculation.formula.model.RulesetType;
import eu.openanalytics.phaedra.calculation.hitcall.HitCallService;
import eu.openanalytics.phaedra.calculation.hook.CalculationHookManager;
import eu.openanalytics.phaedra.calculation.jep.JEPCalculation;
import eu.openanalytics.phaedra.calculation.jep.JEPFormulaDialog;
import eu.openanalytics.phaedra.calculation.norm.NormalizationException;
import eu.openanalytics.phaedra.calculation.norm.NormalizationService;
import eu.openanalytics.phaedra.calculation.outlier.OutlierDetectionService;
import eu.openanalytics.phaedra.calculation.stat.StatService;
import eu.openanalytics.phaedra.model.plate.PlateService;
import eu.openanalytics.phaedra.model.plate.util.PlateUtils;
import eu.openanalytics.phaedra.model.plate.vo.Compound;
import eu.openanalytics.phaedra.model.plate.vo.Experiment;
import eu.openanalytics.phaedra.model.plate.vo.FeatureValue;
import eu.openanalytics.phaedra.model.plate.vo.Plate;
import eu.openanalytics.phaedra.model.plate.vo.Well;
import eu.openanalytics.phaedra.model.protocol.util.ProtocolUtils;
import eu.openanalytics.phaedra.model.protocol.vo.Feature;
import eu.openanalytics.phaedra.model.protocol.vo.ProtocolClass;
import eu.openanalytics.phaedra.validation.ValidationService.PlateCalcStatus;

/**
 * This service performs plate calculations. A plate calculation consists of several steps:
 * <ol>
 * <li>Remove any stale values from cache (stat cache, normalization cache, etc)</li>
 * <li>Calculate raw values for features that have a calculation formula set.</li>
 * <li>Calculate normalized values for features that have a normalization method set.</li>
 * <li>Calculate some commonly used statistics (min, mean, max, zprime, etc)</li>
 * <li>Set plate calculation status flags and trigger post-calculation events (e.g. dose-response curve fitting)</li>
 * </ol>
 */
public class CalculationService {

	private static CalculationService instance = new CalculationService();

	private CalculationHookManager calculationHookManager;
	private Map<Plate, PlateDataAccessor> dataAccessors;

	private CalculationService() {
		// Hidden constructor
		calculationHookManager = new CalculationHookManager();
		dataAccessors = new ConcurrentHashMap<>();
	}

	public static CalculationService getInstance() {
		return instance;
	}


	/**
	 * Obtain a {@link PlateDataAccessor} for a plate.
	 * <p>
	 * This is the preferred way of retrieving well data, as it automatically
	 * deals with caching and normalization.
	 * </p>
	 * @param plate The plate to get an accessor for.
	 * @return A data accessor for the given plate.
	 */
	public PlateDataAccessor getAccessor(Plate plate) {
		PlateDataAccessor accessor = dataAccessors.get(plate);
		if (accessor == null) {
			accessor = new PlateDataAccessor(plate);
			dataAccessors.put(plate, accessor);
		}
		return accessor;
	}

	/**
	 * Force the full recalculation of a plate, including any calculated features
	 * that reference subwell data.
	 * <p>
	 * Note that this may be a slow operation, as subwell-based calculated features
	 * typically involve large subwell data reads.
	 * Use this only when a plate's subwell data has changed, e.g. after a cell classification
	 * process has completed.
	 * </p>
	 * @param plate The plate whose data should be recalculated.
	 */
	public void triggerSubWellCalculation(Plate plate) {
		calculate(plate, CalculationMode.FULL);
	}

	/**
	 * Force the recalculation of a plate.
	 * 
	 * @param plate The plate whose data should be recalculated.
	 */
	public void calculate(Plate plate) {
		calculate(plate, CalculationMode.NORMAL);
	}

	/**
	 * Force the calculation of a plate at the given calculation mode.
	 * 
	 * @param plate The plate to recalculate.
	 * @param mode The mode: light, normal or full.
	 */
	public void calculate(Plate plate, CalculationMode mode) {

		// Security check
		SecurityService.getInstance().checkWithException(Permissions.PLATE_CALCULATE, plate);

		if (mode == CalculationMode.LIGHT) {
			// A minor calculate only clears the stat cache and fires an event.
			// It is used when sample wells are rejected/accepted.

			// Purge all current values from the caches.
			NormalizationService.getInstance().purgeCache(plate);
			StatService.getInstance().purgeCache(plate);

			// Fire calculation event.
			ModelEvent event = new ModelEvent(plate, ModelEventType.Calculated, 0);
			ModelEventService.getInstance().fireEvent(event);
		} else {
			// NORMAL and FULL calculation modify the plate, so perform pre-calculation checks (e.g. validation) first.
			calculationHookManager.preCalculation(plate);
		}

		if (mode == CalculationMode.FULL) {
			// Recalculate calculated features with "subwell data changed" trigger
			List<Feature> features = PlateUtils.getFeatures(plate);
			Collections.sort(features, ProtocolUtils.FEATURE_CALC_SEQUENCE);
			for (Feature f: features) {
				if (!f.isNumeric()) continue;
				if (CalculationTrigger.SubwellDataChange.matches(f)) {
					getAccessor(plate).forceFeatureCalculation(f);
				}
			}
		}

		if (mode == CalculationMode.NORMAL || mode == CalculationMode.FULL) {
			EclipseLog.info("Calculating " + plate, Activator.getDefault());
			
			plate.setCalculationError("");
			plate.setCalculationStatus(PlateCalcStatus.CALCULATION_NEEDED.getCode());
			plate.setCalculationDate(new Date());

			boolean calculationOk = true;

			// Purge all current values from the caches.
			NormalizationService.getInstance().purgeCache(plate);
			StatService.getInstance().purgeCache(plate);
			StatService.getInstance().togglePersistentStatsEnabled(plate, false);

			// Reset the accessor (only the calculated features).
			getAccessor(plate).reset(false);

			// Update the feature values in the database.
			List<Feature> features = PlateUtils.getFeatures(plate);
			Collections.sort(features, ProtocolUtils.FEATURE_CALC_SEQUENCE);

			long protocolClassId = ProtocolUtils.getProtocolClass(plate).getId();
			Map<Long, FormulaRuleset> outlierDetectionRulesets = FormulaService.getInstance().getRulesetsForProtocolClass(protocolClassId, RulesetType.OutlierDetection.getCode());
			Map<Long, FormulaRuleset> hitCallRulesets = FormulaService.getInstance().getRulesetsForProtocolClass(protocolClassId, RulesetType.HitCalling.getCode());
			
			for (Feature f: features) {
				if (!f.isNumeric()) continue;

				// A calculated feature: force recalculation.
				if (CalculationTrigger.PlateRecalc.matches(f)) {
					try {
						getAccessor(plate).forceFeatureCalculation(f);
					} catch (CalculationException e) {
						plate.setCalculationError("Calculation feature failed: " + f.getDisplayName());
						EclipseLog.error(plate.getCalculationError(), e, Activator.PLUGIN_ID);
						calculationOk = false;
						break;
					}
				}

				// Perform outlier detection, if the feature has any outlier detection rules attached to it.
				FormulaRuleset outlierDetectionRuleset = outlierDetectionRulesets.get(f.getId());
				if (outlierDetectionRuleset != null 
						&& outlierDetectionRuleset.getRules() != null
						&& !outlierDetectionRuleset.getRules().isEmpty()) 
					OutlierDetectionService.getInstance().runOutlierDetection(outlierDetectionRuleset, plate);
				
				String norm = f.getNormalization();
				if (norm != null && !norm.equals(NormalizationService.NORMALIZATION_NONE)) {
					// Apply normalization and save the new values.
					double[] normValues = new double[plate.getWells().size()];
					for (Well well : plate.getWells()) {
						int row = well.getRow();
						int col = well.getColumn();
						int wellNr = PlateUtils.getWellNr(well);
						try {
							double val = NormalizationService.getInstance().getNormalizedValue(plate, f, norm, row,	col);
							normValues[wellNr - 1] = val;
						} catch (NormalizationException e) {
							if (f.isRequired()) {
								plate.setCalculationError(e.getMessage());
								calculationOk = false;
							}
							Arrays.fill(normValues, Double.NaN);
							break;
						}
					}
					PlateService.getInstance().updateWellDataNorm(plate, f, normValues);
				}
				
				// Perform hit calling, if the feature has any hit calling rules attached to it.
				FormulaRuleset hitCallRuleset = hitCallRulesets.get(f.getId());
				if (hitCallRuleset != null) HitCallService.getInstance().runHitCalling(hitCallRuleset, plate);
			}

			// Calculate and save persistent stats (i.e. "quick-access" stats)
			try {
				StatService.getInstance().updatePersistentPlateStats(plate);
				StatService.getInstance().togglePersistentStatsEnabled(plate, true);
			} catch (CalculationException e) {
				if (calculationOk) {
					plate.setCalculationError(e.getMessage() + " for plate statistics!");
					calculationOk = false;
				}
			}

			if (calculationOk) {
				plate.setCalculationStatus(PlateCalcStatus.CALCULATION_OK.getCode());
			} else {
				plate.setCalculationStatus(PlateCalcStatus.CALCULATION_ERROR.getCode());
			}
			PlateService.getInstance().updatePlate(plate);

			// Allow post-calculation operations to be executed (e.g. curve fitting)
			calculationHookManager.postCalculation(plate);

			ModelEvent event = new ModelEvent(plate, ModelEventType.Calculated, 0);
			ModelEventService.getInstance().fireEvent(event);
		}
	}

	/**
	 * Get a list of plates that make up the same multiplo test.
	 * Always includes the given plate itself.
	 * <p>
	 * E.g. if a multiplo experiment is set to group by a plate property named 'Virus',
	 * this method will return all plates in that experiment that have the same
	 * value for that property.
	 * </p>
	 *
	 * @param plate The plate whose multiplo siblings must be retrieved.
	 * @return A list of multiplo-linked plates.
	 */
	public List<Plate> getMultiploPlates(Plate plate) {
		List<Plate> multiploPlates = new ArrayList<>();
		if (plate == null) return multiploPlates;
		else multiploPlates.add(plate);

		multiploPlates.addAll(MultiploMethod.get(plate.getExperiment()).getMultiploPlates(plate));
		return multiploPlates;
	}
	
	/**
	 * Get a list of compounds that were tested in multiplo in the same experiment.
	 * See also {@link CalculationService#getMultiploPlates(Plate)}.
	 * 
	 * @param compound The compound whose multiplo siblings must be retrieved.
	 * @return A list of multiplo-linked compounds.
	 */
	public List<Compound> getMultiploCompounds(Compound compound) {
		return getMultiploPlates(compound.getPlate()).stream()
				.flatMap(p -> PlateService.streamableList(p.getCompounds()).stream())
				.filter(c -> c.getType().equals(compound.getType()) && c.getNumber().equals(compound.getNumber()))
				.collect(Collectors.toList());
	}
	
	/**
	 * Check whether an experiment is configured for multiplo.
	 * 
	 * @param exp The experiment to check.
	 * @return True if the experiment has a multiplo method configured.
	 */
	public boolean isMultiplo(Experiment exp) {
		return MultiploMethod.get(exp) != MultiploMethod.None;
	}
	
	
	public boolean isMultiploPlate(Plate plate) {
		List<Plate> result = getMultiploPlates(plate);
		return result != null && result.size() > 1;
	}
	
	// Note: should only be called from PlateDataAccessor so values can be cached.
	/* package */ List<FeatureValue> runCalculatedFeature(Feature f, Plate p) {

		if (f == null || !f.isCalculated()) {
			throw new CalculationException("Feature " + f + " is not a calculated feature");
		}

		CalculationFormula formula = null;
		long formulaId = f.getCalculationFormulaId();
		if (formulaId > 0) {
			formula = FormulaService.getInstance().getFormula(formulaId);
			FormulaService.getInstance().validateFormula(formula);
		}
		String customFormula = f.getCalculationFormula();
		
		if (formula == null && customFormula == null) {
			throw new CalculationException("Cannot calculate: feature " + f + " has no formula");
		}

		List<FeatureValue> results = Collections.synchronizedList(new ArrayList<FeatureValue>());
		if (!PlateUtils.getProtocolClass(p).equals(f.getProtocolClass())) {
			// This feature belongs to another protocol class. Don't even try to calculate it.
			return results;
		}

		double[] calcValues = null;
		
		if (formula != null) {
			calcValues = FormulaService.getInstance().evaluateFormula(p, f, formula);
			for (int i = 0; i < calcValues.length; i++) {
				FeatureValue calculatedValue = new FeatureValue();
				calculatedValue.setFeature(f);
				calculatedValue.setWell(PlateUtils.getWell(p, i + 1));
				calculatedValue.setRawNumericValue(calcValues[i]);
				results.add(calculatedValue);
			}
		} else if (customFormula != null) {
			// Prevents JPA lazy & concurrency issues.
			List<Well> wells = new ArrayList<Well>(p.getWells());
			wells.stream().forEach(well -> well.getAdapter(ProtocolClass.class));
			PlateDataAccessor accessor = getAccessor(p);
			CalculationLanguage lang = CalculationLanguage.get(f.getCalculationLanguage());

			wells.parallelStream().forEach(well -> {
				Double numericResult = null;
				try {
					String result = lang.eval(customFormula, accessor, well, f);
					numericResult = Double.parseDouble(result);
				} catch (ScriptException | CalculationException | NumberFormatException e) {
					numericResult = Double.NaN;
				}

				FeatureValue calculatedValue = new FeatureValue();
				calculatedValue.setFeature(f);
				calculatedValue.setWell(well);
				calculatedValue.setRawNumericValue(numericResult);
				results.add(calculatedValue);
			});
			
			calcValues = new double[results.size()];
			for (FeatureValue r: results) {
				calcValues[PlateUtils.getWellNr(r.getWell())-1] = r.getRawNumericValue();
			}
		}

		// Save the newly calculated values to the database.
		PlateService.getInstance().updateWellDataRaw(p, f, calcValues);
		
		return results;
	}

	public static class CalculationLanguage {

		private static CalculationLanguage[] languages;
		static {
			String[] ids = ScriptService.getInstance().getEngineIds();
			languages = new CalculationLanguage[ids.length];
			for (int i = 0; i < ids.length; i++) {
				languages[i] = new CalculationLanguage(ids[i], ScriptService.getInstance().getEngineLabel(ids[i]));
			}
		}
		
		private String id;
		private String label;

		CalculationLanguage(String id, String label) {
			this.id = id;
			this.label = label;
		}

		public String getId() {
			return id;
		}
		
		public String getLabel() {
			return label;
		}
		
		public String eval(String formula, PlateDataAccessor accessor, Well well, Feature feature) throws ScriptException {
			String result = "";
			Map<String, Object> context = new HashMap<String, Object>();
			if ("jep".equals(id)) {
				result = "" + JEPCalculation.evaluate(formula, well);
			} else if ("r".equals(id)) {
				context.put("plateId", well.getPlate().getId());
				context.put("wellId", well.getId());
				context.put("wellNr", PlateUtils.getWellNr(well));
				context.put("featureId", feature.getId());
				Object retVal = ScriptService.getInstance().executeScript(formula, context, id);
				if (retVal != null) result = retVal.toString();
			} else {
				context.put("data", accessor);
				context.put("well", well);
				context.put("feature", feature);
				Object retVal = ScriptService.getInstance().executeScript(formula, context, id);
				if (retVal != null) result = retVal.toString();
			}
			return result;
		}

		public String openEditor(Shell shell, String formula, ProtocolClass pClass) {
			String retVal = null;
			if ("jep".equals(id)) {
				JEPFormulaDialog editor = new JEPFormulaDialog(shell, pClass);
				editor.setFormula(formula);
				if (editor.open() == Window.OK) retVal = editor.getFormula();
			} else {
				StringBuilder newScript = new StringBuilder(formula);
				Dialog editor = ScriptService.getInstance().createScriptEditor(newScript, id, shell);
				if (editor != null && editor.open() == Window.OK) {
					retVal = newScript.toString();
				}
			}
			return retVal;
		}

		public static CalculationLanguage[] getLanguages() {
			return languages;
		}
		
		public static CalculationLanguage get(String id) {
			return Arrays.stream(languages).filter(l -> l.getId().equals(id)).findAny().orElse(null);
		}
	}

	public enum CalculationTrigger {
		PlateRecalc("On every plate recalculation"),
		SubwellDataChange("Only when sub-well data changes");

		private String label;

		CalculationTrigger(String label){
			this.label = label;
		}

		public String getLabel() {
			return label;
		}

		public boolean matches(Feature f) {
			return f.isCalculated() && name().equals(f.getCalculationTrigger());
		}
	}

	public enum CalculationMode {
		LIGHT("Light","Only reset cached values"),
		NORMAL("Normal","Calculate well features, apply normalization and fit dose-response curves"),
		FULL("Full","As Normal, but also calculate subwell-based well features");

		private String label;
		private String description;

		private CalculationMode(String label, String description) {
			this.label = label;
			this.description = description;
		}

		public String getLabel() {
			return label;
		}

		public String getDescription() {
			return description;
		}
	}
	
	public enum MultiploMethod {
		
		None("This experiment does not contain any plates or compounds screened in multiplo.", plate -> Collections.emptyList()),
		
		AllPlates("All plates of the experiment form a single pool of multiplo plates.",
				(plate) -> {
					List<String> nrs = PlateService.streamableList(plate.getWells()).stream()
							.sorted(Comparator.comparingInt(w -> PlateUtils.getWellNr(w)))
							.map(w -> w.getCompound() != null ? w.getCompound().getNumber() : null)
							.collect(Collectors.toList());
					
					return PlateService.getInstance().getPlates(plate.getExperiment()).stream()
						.filter(p -> p != plate)
						.filter(p -> {
							// Non-compound plates should be considered multiplo always.
							if (nrs.isEmpty() 
									&& p.getCompounds().isEmpty()) 
								return true;

							// Compound plates are only multiplo if they share all compound numbers.
							List<String> pCompoundNrs = PlateService.streamableList(p.getWells()).stream()
									.sorted(Comparator.comparingInt(w -> PlateUtils.getWellNr(w)))
									.map(w -> w.getCompound() != null ? w.getCompound().getNumber() : null)
									.collect(Collectors.toList());
							
							if (pCompoundNrs.equals(nrs) 
									&& nrs.equals(pCompoundNrs)) {
								return true;
							}
							return false;
						})
						.collect(Collectors.toList());
				}),
		
		Property("Multiplo plates are identified via a plate property, such as 'mother-id', that is"
				+ " set on the plate during import or plate definition linking."
				+ " The name of the property should be set as the multiplo parameter.",
			plate -> {
				String propName = plate.getExperiment().getMultiploParameter();
				String propValue = PlateService.getInstance().getPlateProperty(plate, propName);
				if (propValue == null || propValue.isEmpty()) return Collections.emptyList();
	
				return PlateService.getInstance().getPlates(plate.getExperiment()).stream()
						.filter(p -> p != plate && propValue.equals(PlateService.getInstance().getPlateProperty(p, propName)))
						.collect(Collectors.toList());
		}),
		
		BarcodePattern("Multiplo plates are identified via their barcode, or a portion of their barcode."
				+ " A regular expression containing at least one group should be set as the multiplo parameter.",
			plate -> {
				String regex = plate.getExperiment().getMultiploParameter();
				if (regex == null || regex.isEmpty()) return Collections.emptyList();
				
				Pattern pattern = Pattern.compile(regex);
				Matcher m = pattern.matcher(plate.getBarcode());
				if (!m.matches() || m.groupCount() == 0) return Collections.emptyList();
				String matchValue = m.group(1);
				
				return PlateService.getInstance().getPlates(plate.getExperiment()).stream()
						.filter(p -> {
							Matcher matcher = pattern.matcher(p.getBarcode());
							return (p != plate && matcher.matches() && matcher.group(1).equals(matchValue));
						})
						.collect(Collectors.toList());
		}),
		
		AnnotationFeature("Multiplo plates are identified by an annotation feature which is parsed during the data capture process.",
			plate -> {
				Experiment plateExperiment = plate.getExperiment();
				
				String annotationName =  plateExperiment.getMultiploParameter();
				Feature annotationFeature = ProtocolUtils.getFeatureByName(annotationName, plateExperiment.getProtocol().getProtocolClass());
				
				if (annotationFeature != null) {
					List<FeatureValue> annotationFeatures = PlateService.getInstance().getWellData(plate, Arrays.asList(annotationFeature));
					Collections.sort(annotationFeatures, Comparator.comparingInt(af -> PlateUtils.getWellNr(af.getWell())));
					
					List<String> annotationFeatureValues = annotationFeatures.stream()
						.map(afv -> afv.getRawStringValue())
						.collect(Collectors.toList()); 
				
					return PlateService.getInstance().getPlates(plateExperiment).stream()
							.filter(p -> p != plate)
							.filter(p -> {
								// Plate are only multiplo if the plates contain the same annotation feature raw value
								List<FeatureValue> features = PlateService.getInstance().getWellData(p, Arrays.asList(annotationFeature));
								Collections.sort(features, Comparator.comparingInt(f -> PlateUtils.getWellNr(f.getWell())));
								
								List<String> featureValues = features.stream()
										.map(fv -> fv.getRawStringValue())
										.collect(Collectors.toList()); 
								
								if (annotationFeatureValues.equals(featureValues) 
										&& featureValues.equals(annotationFeatureValues)) {
									return true;
								}
								return false;
							})
							.collect(Collectors.toList());
				} else {
					return Collections.emptyList();
				}
			});
		
		private String description;
		private Function<Plate, List<Plate>> multiploPlateGetter;
		
		private MultiploMethod(String description, Function<Plate, List<Plate>> multiploPlateGetter) {
			this.description = description;
			this.multiploPlateGetter = multiploPlateGetter;
		}
		
		public static MultiploMethod get(Experiment exp) {
			return get(exp.getMultiploMethod());
		}
		
		public static MultiploMethod get(String expMethod) {
			for (MultiploMethod m: values()) {
				if (m.toString().equals(expMethod)) return m;
			}
			return None;
		}
		
		public String getDescription() {
			return description;
		}
		
		public List<Plate> getMultiploPlates(Plate plate) {
			//TODO This may invoke a DB query (PlateService.getPlates) per invocation, see implementations above.
			return multiploPlateGetter.apply(plate);
		}
	}
}
