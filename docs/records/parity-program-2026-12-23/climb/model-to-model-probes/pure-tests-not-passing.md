# legend-engine's model-to-model Pure tests the spike does not pass, by cause (88f5d98e, DuckDB)

183 of 231. `wrong`: lite answers and the answer differs; `refused`: lite refuses by name.

## 44 wrong: a checked fetch leaves out the source record

- `alloy::chain::dataQuality::constraintFailureAtNestedPropertyChain`
- `alloy::chain::dataQuality::constraintFailureAtRootChain`
- `alloy::chain::filter::filterOnBothMappings`
- `alloy::chain::filter::filterOnBridgeToDestMapping`
- `alloy::chain::filter::filterOnSourceToBridgeMapping`
- `alloy::chain::parameters::qualifiedPropertyAccessWithConstantParameter`
- `alloy::chain::parameters::qualifiedPropertyAccessWithVariableParameter`
- `alloy::chain::simple::simpleChainSerializeFlatChecked`
- `alloy::chain::simple::simpleChainSerializeNestedChecked`
- `alloy::chain::simple::simpleChainSerializeNestedCheckedMultiObject`
- `alloy::constraints::constraintOnOptionalFieldCanFail`
- `alloy::constraints::constraintOnOptionalFieldCanSucceed`
- `alloy::constraints::constraintOnUnmappedRequiredComplexTypeFieldCanFail`
- `alloy::constraints::constraintOnUnmappedRequiredComplexTypeFieldCanSucceed`
- `alloy::constraints::constraintOnUnmappedRequiredFieldCanFail`
- `alloy::constraints::constraintOnUnmappedRequiredFieldCanSucceed`
- `alloy::constraints::testGraphFetchWithPackageConflictingPropertyName`
- `alloy::constraints::testIsDistinctConstraint`
- `alloy::constraints::testIsEqualConstraint`
- `alloy::constraints::testSourceConstraintsWhenRelatedTargetPropertiesAreNotSpecifiedOnGraphFetchTree`
- `alloy::constraints::testSourceConstraintsWithNew`
- `alloy::constraints::testTargetConstraintsWhenRequiredPropertiesAreNotSpecifiedOnGraphFetchTree`
- `alloy::dataQuality::canDefineConstraintAndInheritFromAClassThatDoesNotDefineConstraintsAndFailForInvalidData`
- `alloy::dataQuality::canDefineConstraintAndInheritFromAClassThatDoesNotDefineConstraintsAndPassForValidData`
- `alloy::dataQuality::canUseGraphFetchCheckedWhenNoConstraints`
- `alloy::dataQuality::canUseGraphFetchCheckedWhenNoConstraintsInherited`
- `alloy::dataQuality::checkEqualsOnPropertyReturningNull`
- `alloy::dataQuality::constraintsAreInheritedAndFailForInvalidData`
- `alloy::dataQuality::constraintsAreInheritedAndPassForValidData`
- `alloy::dataQuality::constraintsFailForInvalidDataOneDefect`
- `alloy::dataQuality::constraintsFailForInvalidDataTwoDefects`
- `alloy::dataQuality::constraintsPassForValidData`
- `alloy::dataQuality::fetchGraphIsExpandedToAccomodateImplicitConstraintPropertiesOnSource`
- `alloy::dataQuality::fetchGraphIsExpandedToAccomodateImplicitConstraintPropertiesOnTarget`
- `alloy::dataQuality::fetchGraphIsExpandedfForInheritedConstraintWithQualifier`
- `alloy::dataQuality::returnCheckResultWithDefectForConstraintViolationOnSource`
- `alloy::dataQuality::returnCheckResultWithDefectForConstraintViolationOnTarget`
- `alloy::dataQuality::returnCheckResultWithDefectForMultiplicityConstructionViolationOnSource`
- `alloy::dataQuality::returnCheckResultWithoutDefectForConstraintViolationOnSourceWhenConstraintsSuppressed`
- `alloy::dataQuality::returnCheckResultWithoutDefectForConstraintViolationOnTargetWhenConstraintsSuppressed`
- `alloy::dataQuality::unmappedConstraintPropertiesCauseDefects`
- `alloy::dataQuality::unmappedConstraintPropertiesViaQualifierCauseDefects`
- `alloy::filter::canFilterInAMappingChecked`
- `alloy::simple::canMapBetweenClassesWithTheSameNameChecked`

## 19 refused: a subtype test or a match over a source's object

- `alloy::simple::simpleSerializeOfOneObjectWithMultiLevelInheritance`
- `alloy::simple::simpleSerializeOfOneObjectWithSubType`
- `alloy::simple::simpleSerializeOfOneObjectWithSubTypeChecked`
- `alloy::simple::simpleSerializeOfOneObjectWithSubTypeNameOnlyTypeReference`
- `alloy::simple::simpleSerializeOfOneObjectWithSubTypeNameOnlyTypeReferenceChecked`
- `alloy::simple::simpleSerializeOfOneObjectWithSubTypeNameOnlyTypeReferenceHasDefectsIfMultipleClassesMatch`
- `alloy::simple::simpleSerializeOfOneObjectWithSubTypeSameNameFullyQualifiedSerialize`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_instanceOf`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_instanceOf_Checked`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_match`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_match_functionCall`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_noPropertyAccess_instanceOf`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_noPropertyAccess_instanceOf_checked`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_noPropertyAccess_instanceOf_returnBooleanValue`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_noPropertyAccess_match`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_noPropertyAccess_match_functionCall`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testMultipleSubTypes_noPropertyAccess_match_functionCall_checked`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testSingleSubType`
- `alloy::simple::withSubType::rootLevel::sourceRoot::testSingleSubType_Checked`

## 12 refused: out of the program's scope: XML, a later family

- `xmlStore::simple::xmlDeserializeComplexObject`
- `xmlStore::simple::xmlDeserializeComplexObjectChecked`
- `xmlStore::simple::xmlDeserializeValueWithoutTagObject`
- `xmlStore::simple::xmlIgnoresUnwantedValues`
- `xmlStore::simple::xmlSerializeOfMultipleObjects`
- `xmlStore::simple::xmlSerializeOfMultipleObjectsChecked`
- `xmlStore::simple::xmlSerializeOfObjectWithAttributes`
- `xmlStore::simple::xmlSerializeOfOneObject`
- `xmlStore::simple::xmlSerializeOneObjectReverse`
- `xmlStore::simple::xmlSupportForEmptyValues`
- `xmlStore::simple::xmlSupportForPrimitivesAndEnumerations`
- `xmlStore::simple::xmlSupportForReplacementUnsupportedCharactersInNames`

## 9 refused: a function and a mapping of one name

- `alloy::autoMapping::testComplexTypePassThrougSourceTreeCalculationWithSubType`
- `alloy::autoMapping::testComplexTypePassThroughAtPropertyLevel`
- `alloy::autoMapping::testComplexTypePassThroughSimple`
- `alloy::autoMapping::testComplexTypePassThroughViaPropertyAccess`
- `alloy::autoMapping::testComplexTypePassThroughViaUserDefinedFunction`
- `alloy::autoMapping::testComplexTypePassThroughWithNestedProperties`
- `alloy::autoMapping::testComplexTypePassThroughWithNestedSubType`
- `alloy::autoMapping::testComplexTypePassThroughWithSubType`
- `alloy::autoMapping::testComplexTypePassThroughWithoutAnyOtherProperty`

## 8 refused: a function lite does not have

- `alloy::multiStep::testMultiLevelModelToModelTransformation`
- `alloy::multiStep::testMultiLevelModelToModelTransformationChecked`
- `alloy::simple::TargetClassInstantiation`
- `alloy::simple::mapFunction::simpleM2MUsingMap`
- `alloy::simple::simpleM2MMappingUsingExplicitAssert`
- `alloy::simple::simpleM2MMappingUsingImplicitAssert`
- `alloy::simple::simpleSerializeOfOneObjectWithMultipleSubTypesForAutoMapping`
- `simple::testPropertyMappingWithFunctions`

## 7 refused: an expression over objects lite does not plan yet

- `alloy::constraints::testSourceConstraintsWithNewPropertyAssociation`
- `alloy::extractEnumValue::testExtractEnumValueM2MWithEmptyInput`
- `alloy::extractEnumValue::testExtractEnumValueM2MWithEmptyValue`
- `alloy::extractEnumValue::testExtractEnumValueM2MWithNonEmptyInput`
- `alloy::match::checkMatchReturnMultiplicity`
- `alloy::simple::canUseExternalEnumValuesInMapping`
- `alloy::simple::canUseExternalEnumValuesInMappingFilter`

## 7 refused: a model-to-model explosion (property*)

- `alloy::explosion::testBasicExplosion`
- `alloy::explosion::testExplosionWithEnums`
- `alloy::explosion::testMultiplePropertyExplosion`
- `alloy::explosion::testTargetConstraintsViolatedWithExplosion`
- `simple::testCartesianOnAssociation`
- `simple::testCartesianOnAssociationMultiProperty`
- `simple::testCartesianOnAssociationMultiPropertyOptional`

## 7 refused: a serialize option lite does not have

- `alloy::simple::supportForDateTimeNoSubsecondsSerializedWithNanoseconds`
- `alloy::simple::supportForDateTimePartialNoMinutesSerializedWithNanoseconds`
- `alloy::simple::supportForDateTimePartialNoSecondsSerializedWithNanoseconds`
- `alloy::simple::supportForDateTimePartialSubsecondsSerializedWithNanoseconds`
- `alloy::simple::supportForDateTimeTimezone`
- `alloy::simple::supportForDateTimeTimezoneWithNanoseconds`
- `alloy::simple::supportForDateTimeWithDifferentTimezone`

## 7 refused: a model connection of objects as the source

- `filter::testTypeFilter`
- `filter::testTypeFilterThoughProject`
- `filter::testTypeFilterWithExtendedPrimitives`
- `simple::testSimpleAssociation`
- `simple::testSimpleFilter`
- `simple::testSimpleProject`
- `simple::testSimpleProjectAsso`

## 6 refused: a Measure's unit as a type

- `alloy::units::testModelToModelMappingOfUnitToUnitInSameMeasure`
- `alloy::units::testModelToModelMappingOfUnitToUnitTypeAndValue`
- `alloy::units::testModelToModelMappingOfUnitTypeAndValueToUnit`
- `alloy::units::testUnitToUnitIdentityMapping`
- `alloy::units::testUnitToUnitIdentityMappingWithExtendedPrimitives`
- `alloy::units::unitMappingPlanGenerationTest`

## 6 refused: an assert on the order of rows no sort gives

- `createInstances::testCreateInstances`
- `createInstances::testCreateInstancesWithExtendedPrimitives`
- `delta::testSimpleDelta`
- `filter::testTypeFilterThoughGetter`
- `primitives::testWithPrimitiveTypes`
- `simple::testSimple`

## 5 refused: a property a model-to-model set maps on several lines

- `alloy::simple::simpleSerializeOfOneObjectWithMultipleSubTypes`
- `alloy::simple::testLargeUnionAtProperty`
- `alloy::simple::testSimpleUnionAtProperty`
- `alloy::simple::withSubType::mostSpecific::testAbstractPropertyRoutes`
- `alloy::simple::withSubType::mostSpecific::testMostSpecificWins`

## 4 wrong: the database raises

- `alloy::constraints::testIsDistinctConstraintWithPrimitiveValues`
- `alloy::dataQuality::returnCheckResultWithDefectForAParsingErrorWhichCausesMultiplicityConstructionViolationOnSource`
- `alloy::simple::simpleM2MMappingEpochDateInMicrosecondsToDate`
- `alloy::simple::testDefaultIfEmptyFunctionUsageInMapping`

## 4 refused: a model-to-model property handed on to a class no Pure set maps

- `alloy::explosion::testExplosionAtPropertyLevel`
- `alloy::explosion::testExplosionAtPropertyLevelNotUsingAllProperties`
- `alloy::explosion::testExplosionAtPropertyLevelWithNullResult`
- `alloy::explosion::testMappingWithExplosionAtPropertyLevel`

## 4 refused: a query called through a function value

- `alloy::filterGraphFetch::FilterOnEnum`
- `alloy::filterGraphFetch::filterOnAssociationNonChecked`
- `alloy::filterGraphFetch::simpleFilter`
- `alloy::filterGraphFetch::simpleFilterWithParameter`

## 4 refused: all() over a class mapped by several sets

- `alloy::merge::mergeObjectsModelChainMapping`
- `alloy::merge::testMergeNonRoot`
- `alloy::merge::testPartialMerge`
- `alloy::merge::testSimplemerge`

## 3 refused: a mapping held in a variable

- `alloy::autoMapping::testAutomappedSubtypes`
- `alloy::autoMapping::testComplexTypePassThroughWithConcatenateFunction`
- `alloy::autoMapping::testMultipleComplexTypePassThrough`

## 3 refused: a model-to-model transform lite does not plan yet

- `alloy::constraints::constraintOnUnmappedRequiredComplexTypeViaQualifiedPropertyCanCompile`
- `alloy::dataQuality::returnCheckResultWithDefectForConstraintViolationOnChildOfTarget`
- `alloy::simple::mapSourceToTargetBasedOnNameAndType`

## 3 refused: unnamed: DataError: Cannot cast a collection of size <computed> to multiplicity [N]

- `alloy::milestoning::model::testM2MMappingWithMilestonedModelsWithAllVersions`
- `alloy::milestoning::model::testM2MMappingWithMilestonedModelsWithAllVersionsInRange`
- `alloy::milestoning::model::testM2MMappingWithNonMilestonedTargetAndMilestonedSource`

## 3 refused: a graph fetch over objects

- `alloy::simple::testMappingWithTypeNameAndTypePath`
- `alloy::simple::testMappingWithTypeNameAndTypePathAtPropertyLevel`
- `alloy::simple::testMappingWithTypeNameAndTypePathOnEnum`

## 2 wrong: a value differs

- `alloy::simple::supportForPrimitivesAndEnumerations`
- `alloy::simple::supportForPrimitivesAndEnumerationsChecked`

## 2 refused: unnamed: NotImplementedException: UNION SPIKE, not solved: an object given to a union whose members may each

- `alloy::simple::testDisjointUnionWithOptionalProperties`
- `alloy::simple::testMultiLevelUnion`

## 2 refused: unnamed: TypeInferenceException: in function 'meta::pure::mapping::modelToModel::test::shared::dest::Primitiv

- `alloy::simple::testPrimitiveTypeMapping`
- `alloy::simple::testPrimitiveTypeMapping2`

## 2 refused: typeName of a semi-structured value

- `alloy::union::testUnionSubTypeSource`
- `alloy::union::testUnionSubTypeSourceWithType`

## 1 refused: unnamed: type: deferred let binding '$tree' has no type outside a consuming call position (tree/colspec bindi

- `alloy::autoMapping::testComplexTypePassThrougSourceTreeCalculation`

## 1 refused: a file lite does not parse

- `alloy::filter::canFilterInAMappingOnChildObjects`

## 1 refused: unnamed: type: unbound type variable T

- `alloy::filterGraphFetch::filterOnAssociationChecked`

## 1 refused: unnamed: TypeInferenceException: in function 'meta::pure::mapping::modelToModel::test::alloy::milestoning::mo

- `alloy::milestoning::model::testM2MMappingWithNestedMilestonedTargetAndMilestonedSource`

## 1 refused: a model-to-model graph fetch child read from an object nested in its source

- `alloy::simple::canHandleNilInNewInComplexProperty`

## 1 refused: unnamed: NotImplementedException: positional pick (at/first) over an UNORDERED navigation is not supported ye

- `alloy::simple::canUseFunctionsInAMapping`

## 1 refused: unnamed: AssertFailed: assertEquals (sql-text, rows underivable — NotImplementedException: a data: source's p

- `alloy::simple::simpleGraphFetchAndSerialize`

## 1 refused: a property its class's own set does not map

- `alloy::simple::simpleSerializeOfOneObjectWithSubTypeWithNestedAssosiationChecked`

## 1 refused: unnamed: NotImplementedException: class-typed property '$_gN.address' used as a whole value is graph output (

- `alloy::simple::simpleSerializeOfOneObjectWithSubTypeWithoutAssoc`

## 1 refused: unnamed: NotImplementedException: match arm 'meta::pure::mapping::modelToModel::test::alloy::simple::function

- `alloy::simple::testMatchInMapping`
