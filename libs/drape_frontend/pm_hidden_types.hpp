#pragma once

#include "indexer/feature_data.hpp"

#include <cstdint>
#include <unordered_set>

namespace df
{
// Private Maps: POI types (1- or 2-level prefixes) whose icons and labels the user has hidden.
void SetHiddenPoiTypes(std::unordered_set<uint32_t> types);
bool IsHiddenPoi(feature::TypesHolder const & types);
}  // namespace df
