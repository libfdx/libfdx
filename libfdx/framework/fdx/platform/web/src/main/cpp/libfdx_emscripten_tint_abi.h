#pragma once

// fdx-natives 0.1.1 passes vectors across the Tint inspector boundary using
// begin/end/end-of-storage pointers. Newer Emscripten libc++ headers can
// interpret the second pointer as an element count. Select the matching
// layout before any vector definition. Revisit when updating the prebuilt.
#include <__config>
#ifdef _LIBCPP_ABI_VECTOR_LAYOUT_SIZE_BASED
#undef _LIBCPP_ABI_VECTOR_LAYOUT_SIZE_BASED
#endif
