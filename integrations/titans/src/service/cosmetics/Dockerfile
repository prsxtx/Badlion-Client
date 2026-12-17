FROM node:24-alpine
WORKDIR /app
COPY --chown=node:node staff-cosmetics.mjs ./
COPY --chown=node:node bac-discord.mjs bac-staff.mjs bac-staff.html bac-staff.js bac-staff.css ./
COPY --chown=node:node staff-art ./staff-art
ENV STAFF_COSMETICS_DIR=/app/staff-art
COPY --chown=node:node package.json package-lock.json launcher-social.mjs cosmetic-activity.mjs client-systems.mjs bac.mjs server.mjs ranks.mjs friends.mjs sprays.mjs configs.mjs community.mjs holograms.mjs premium.mjs private-sync.mjs catalog.json config-schema.json config-templates.json seasonal.mjs seasonal.json ./
RUN npm ci --omit=dev --ignore-scripts
RUN mkdir /app/data && chown node:node /app/data
USER node
ENV HOST=0.0.0.0 PORT=8080 DATA_DIR=/app/data TRUST_PROXY=1
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s CMD node -e "fetch('http://127.0.0.1:8080/health').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"
CMD ["node", "server.mjs"]
