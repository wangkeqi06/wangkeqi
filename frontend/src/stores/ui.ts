import { defineStore } from 'pinia'

export const useUiStore = defineStore('ui', {
  state: () => ({
    aiOpen: false,
    aiProductId: null as number | null,
    mobileMenuOpen: false
  }),
  actions: {
    openAi(productId: number | null = null) {
      this.aiProductId = productId
      this.aiOpen = true
    },
    closeAi() {
      this.aiOpen = false
      this.aiProductId = null
    }
  }
})
