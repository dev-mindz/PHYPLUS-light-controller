# Test notes from Thomas (S21, Pre 0.19.32), worked through on feature/material3-expressive

Styling
- [x] 1. Scan chip uses the accent colour (the dot still shows the link state)
- [x] 2. Selected lamp tiles are tinted with the lamp's light colour, not the accent
- [x] 3. No lightning emoji on the Effects button
- [x] 4. Sheet tabs: rounded press/focus state instead of a square block
- [x] 5. Morse: the Sending card is gone; the preview card shows the text being sent

Bugs
- [x] 6. Rotation: the portrait lock is removed (config changes handled, no restart)
- [x] 7. Gesture tips are a one-time dialog, so they no longer squash the lamp grid
- [x] 8. Select all toggles; no lamp selected is allowed
- [ ] 9. Scrolling over an effect tile must not start it
- [x] 10. The sheet reopens on the running effect's tab, otherwise on the last used tab
- [ ] 11. Pulse flicker on the right lamp in the preview

Features
- [x] 12. Sync chip next to "2 of 2" when the lamps show different light
- [ ] 13. Pads strobe behaves like Rapid strobe; strobe speed numbers stay correct
- [ ] 14. Music: hit duration (sustain) slider
