## Explication des endpoints

### Création des tâches

Je me suis concentré sur l’endpoint de création des tâches, car il répond au besoin principal.

J’ai choisi les paramètres d’entrée suivants :

- `rowId` : identifiant de la chambre concernée.
- `scheduledDate` : date prévue pour la tâche.
- `assignedId` : identifiant de l’employé assigné, qui peut être `null`.
- `comment` : commentaire, qui peut être `null`.

Nous récupérons l’établissement courant depuis les headers, puis nous appelons la logique de création de tâche présente dans le service des tâches (`TaskService`).

La création suit les étapes suivantes :

1. Nous recherchons la chambre à partir de son identifiant et de l’établissement courant. Si aucune chambre ne correspond, nous renvoyons une erreur `404`.
2. Si la chambre existe, nous vérifions si des tâches à faire ou en cours lui sont déjà associées. Si c’est le cas, nous renvoyons une erreur HTTP `403`.
3. Si un employé est assigné, nous le recherchons et vérifions qu’il appartient bien à l’établissement courant. Si nous ne le trouvons pas, nous renvoyons une erreur `404`
4. Une fois les vérifications validées, nous créons la tâche et l’associons à l’employé si celui-ci a été renseigné.

## Changements apportés

Modification des filtres liés à Spring Security afin de vérifier que l’identifiant de l’établissement présent dans les headers correspond à celui présent dans le JWT. Ce contrôle renforce la sécurité en empêchant de cibler un autre établissement par une modification des headers et empêche d'atteindre le endpoint inutilement.

## Utilisation de l’IA

Dans un premier temps, J'ai utilisé l’IA en mode génératif pour comprendre le projet dans son ensemble. J'ai notamment analysé le workflow et les entités disponibles.

J'ai ensuite discuté du besoin afin de définir des tâches à la manière d’une user story Jira rédigée sur papier. À partir de ce cadrage, j’ai dicté des instructions à l’IA pour l’utiliser en mode agent et m’aider dans la production de code.

## Ce qu’il reste à faire

Il reste à créer les endpoints permettant de :

- Affecter une tâche à un employé.
- Lister les tâches.
- Consulter une tâche.
- Démarrer une tâche.
- Terminer une tâche et plus particulièrement la notification PMS.

Il reste également à implémenter les règles métiers suivantes :

- Un manager ou un employé doit pouvoir consulter les tâches de son camping en les filtrant par date ou par statut. Une pagination devra être mise en place pour gérer le volume de données.
- Un employé ou un manager doit pouvoir faire évoluer une tâche en respectant l’enchaînement des statuts : « à faire » → « en cours » → « terminée ». Les transitions qui ne respectent pas cet enchaînement, notamment le passage direct de « à faire » à « terminée », doivent être interdites.
- Il reste également un point que je n'ai pas pu analyser vraiment. Le fonctionnement des notifications PMS et la gestion de la file de message

