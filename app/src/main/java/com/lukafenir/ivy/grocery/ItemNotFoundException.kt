package com.lukafenir.ivy.grocery

class ItemNotFoundException(id: Int) : Exception("Item with id $id not found")