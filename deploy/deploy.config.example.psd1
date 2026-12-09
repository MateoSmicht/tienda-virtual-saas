# Copia este archivo como deploy.config.psd1 (en esta misma carpeta) y completalo.
# deploy.config.psd1 no se sube a git.
@{
    # Usuario SSH del VPS
    User       = 'usuario'
    Host       = '149.50.157.188'
    Port       = 5421

    # Carpeta del VPS donde esta clonado el repo (la que tiene docker-compose.yml).
    # Puede empezar con ~ (ej. '~/tienda-virtual-saas').
    ProjectDir = '~/tienda-virtual-saas'

    # Carpeta que sirve Nginx con el frontend compilado
    WebRoot    = '/var/www/tienda-frontend'

    # URL que se prueba al final del deploy
    CheckUrl   = 'https://lumatosystem.com.ar'
}
