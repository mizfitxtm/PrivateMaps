#include "drape_frontend/pm_hidden_types.hpp"

#include "indexer/classificator.hpp"

#include <atomic>
#include <memory>

namespace df
{
namespace
{
// Written on the UI thread, read by tile-reading threads.
std::shared_ptr<std::unordered_set<uint32_t> const> g_hidden = std::make_shared<std::unordered_set<uint32_t> const>();
}  // namespace

void SetHiddenPoiTypes(std::unordered_set<uint32_t> types)
{
  std::atomic_store(&g_hidden, std::make_shared<std::unordered_set<uint32_t> const>(std::move(types)));
}

bool IsHiddenPoi(feature::TypesHolder const & types)
{
  auto const hidden = std::atomic_load(&g_hidden);
  if (hidden->empty())
    return false;
  for (uint32_t t : types)
    if (hidden->count(ftype::Trunc(t, 1)) || hidden->count(ftype::Trunc(t, 2)))
      return true;
  return false;
}
}  // namespace df
