# The front door with the page of all parkings. Needs --build-context dodo=src/main/resources/static,
# because it draws the parkings with the same files as dodo itself.
FROM nginx:1.29-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=dodo brand /usr/share/nginx/html/brand
COPY --from=dodo app/map.js app/map.css app/dom.js /usr/share/nginx/html/app/
COPY page /usr/share/nginx/html
