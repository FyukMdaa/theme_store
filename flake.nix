{
  description = "Shared, generated color themes";

  outputs = {self}: let
    catalog = builtins.fromJSON (builtins.readFile ./dist/themes.json);
  in {
    inherit catalog;
    inherit (catalog) themes;
  };
}
