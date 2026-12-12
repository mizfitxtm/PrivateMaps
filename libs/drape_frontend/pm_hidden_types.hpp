#pragma once

#include "indexer/feature_data.hpp"

#include <cstdint>
#include <unordered_set>

namespace df
{
// Private Maps: POI types (1- or 2-level prefixes) whose icons and labels the user has hidden.
void SetHiddenPoiTypes(std::unordered_set<uint32_t> types);
bool IsHiddenPoi(feature::TypesHolder const & types);
void SetHouseNumbersHidden(bool hidden);
// Navigation-only: hide every icon and place name except fuel, road features (signals, exits) and towns.
void SetSimpleMap(bool simple);
void SetStreetNamesHidden(bool hidden);
bool AreStreetNamesHidden();
bool IsStreet(feature::TypesHolder const & types);
bool IsSimpleMap();
std::unordered_set<uint32_t> GetHiddenPoiTypes();
bool IsHiddenInSimpleMap(feature::TypesHolder const & types);
bool AreHouseNumbersHidden();
}  // namespace df
