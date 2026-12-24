import { onBeforeUnmount, onMounted, ref } from 'vue'

/** 简单的移动端断点检测（<= 768px） */
export function useIsMobile(breakpoint = 768) {
  const query = `(max-width: ${breakpoint}px)`
  const isMobile = ref(typeof window !== 'undefined' ? window.matchMedia(query).matches : false)
  let mql: MediaQueryList | null = null

  function update() {
    isMobile.value = !!mql && mql.matches
  }

  onMounted(() => {
    mql = window.matchMedia(query)
    update()
    if (mql.addEventListener) mql.addEventListener('change', update)
    else mql.addListener(update)
  })

  onBeforeUnmount(() => {
    if (!mql) return
    if (mql.removeEventListener) mql.removeEventListener('change', update)
    else mql.removeListener(update)
  })

  return isMobile
}
